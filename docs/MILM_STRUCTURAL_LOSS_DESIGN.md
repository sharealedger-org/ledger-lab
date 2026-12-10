# MILM Structural-Loss Signal, PostLoss and SpotTest

**Written:** 2026-12-10 15:19 AZT (UTC−07:00), clock read at writing. **Author:** Bob (agent session), recording a design
discussion with the owner on 2026-12-10. **Status:** design record only. Nothing here is implemented or run. No code changed.
Items marked **OWNER** need a decision. Observations are marked with their source; ideas are marked as ideas.
**Blindness:** this document names no generator mechanism or truth sidecar. It is readable by a development session
(see the AIM Blindness Rule in [`AGENTS.md`](../AGENTS.md)).
**Continues:** [`AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](AIM_TWO_TESTS_AND_CCP_SEPARATION.md) §0 (AIM1–5 closed),
[`MILM_DESIGN.md`](MILM_DESIGN.md), and the top entry of [`../SESSION_HANDOFF.md`](../SESSION_HANDOFF.md).

## 1. Names and order (owner decisions, 2026-12-10)

| New name | Old name | What varies | Held fixed |
|---|---|---|---|
| **PostLoss** | Loss | The **substrate**: GL, IL balances, IL plus SJE event sequence | The MILM scorer, the questions it may answer, rows, split |
| **SpotTest** | Prior | The **encoding** (language-prior text model against typed numbers) | The substrate (the best MILM output), task, rows, split |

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
| Kepler (`\|delta\| + \|residual\|`) | Where does what arrived differ from what the accounting path expected? | Yes (the residual) |
| **Structural loss** (new) | Where did posting collapse the most distinguishable events into one number? | No |

A fully reconciled cell has a Kepler residual of zero and can still score high on structural loss. It covers a case Kepler
cannot see. It is a pointer that says "look here", not a diagnosis.

**Integration caution:** Kepler adds dollars to dollars. Any structural term must be commensurable or kept as a separate input,
and must degrade gracefully (zero structural loss reproduces today's ranking), as `rankWithResidual` does.

**Two readings of "model training"** (owner: both are useful):
1. **Feature.** The structural-loss profile is an input the scorer sees next to the typed values.
2. **Target.** The scorer is trained to predict where the structure is high, or where the IL and SJE gain appears, so the posting
   structure becomes the supervision signal. Care: the target is computed from the same events the scorer reads.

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
5. Which commensurable form should a structural term take next to Kepler's `|delta| + |residual|`?
6. Which reading of "model training" comes first, feature or target?
7. N and labeller for the Level 2 labelling.
8. The Dec 2 run `run_20261202_082648` (views pass about 2 hours, no `corpus_end`) is still uninvestigated.
