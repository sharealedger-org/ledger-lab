# Track D / AIM: AI and financial exploration

> **MIXED, partly CLOSED to AIM development sessions (2026-12-10).** Historical entries in this file name eVA behavioural archetype classes and synthetic-population design. Do not use them as specification; stop at such detail. See the AIM Blindness Rule in AGENTS.md.

The [local MILM prototype](../../../99-interpretation/milm/README.md)
launches with `bash scripts/start_milm.sh`. It serves live label matches,
metric previews, ranked completions, and a supporting relationship view.
The next AIM work is the fund-balance discipline case over retained CCP
outputs and independently published Virginia controls. The [Git fixture](../../../data/test_evidence/ccp_20261206/README.md)
contains one cutoff across all eight IPID partitions. Discovery sessions will expose which additional
engine capabilities are worth building.
The initial metric previews are event choices. Selecting one opens the
total and fixture scope for that event.
The selected amount can open its supporting rows directly. Its label buttons
let the user pivot one dimension while keeping the other filters in place.
The confirmed context sits beneath the question, followed by the answer and
its supporting rows. Evidence keeps amounts visible and offers party drill-down
and a return to the prompt for a follow-up with the same context.
Fiscal-year rows indicate that they narrow the session, and the chosen
year appears in Session context. Copy context preserves confirmed labels
across a reload or a new tab. Single-value dimensions
remain under Other dimensions when they cannot narrow the scope. After a
year selection, MILM shows the strongest available narrowing suggestion
beside the total, including its Kepler score and the driving tuple's
comparison to its fixture median. The interface explains why the tuple stands out
and how it contributes to the current total. The user can ask MILM about
the suggestion using the checked score inputs and selected context.
The suggestion separates the labels that admit candidates from the score
factors that rank them, including zero residuals and neutral multipliers.
After selecting a party, the right panel offers related periods or events
from the fixture and keeps Ask MILM available for a new follow-up. It shows
Thinking while the model responds and omits choices that repeat the active
context.
The commodity drill-down checks load and totals. Use partial questions,
ranked completions and evidence inspection for the discovery sessions. See
the [next-session plan](../../../docs/NEXT_SESSION_PLAN.md) for the sequence.
The [retained-output assessment](../../../docs/AIM_RETAINED_OUTPUTS_ASSESSMENT.md)
identifies the first snapshot, platform and engine responsibilities, and scoring.

The owner distinguishes [metric-informed drilldown, discovery, and discipline](../../../docs/AIM_RETAINED_OUTPUTS_ASSESSMENT.md#milm-capabilities).
The first two are available in the prototype. Metric-informed discipline is
the next design step for larger questions.
The first case is the [revenue, expenditure, and fund-balance roll-forward](../../../docs/AIM_RETAINED_OUTPUTS_ASSESSMENT.md#first-metric-informed-discipline-case),
with a published Virginia control and explicit scope comparisons.

The interface identifies Drilldown and Discovery as two modes of the same
session. Discovery preserves prior answers and inspected supporting rows
in an expandable trail, then opens the new answer beside remaining questions.
Each expanded step offers Copy context for the labels at that step.
The trail groups steps under the starting exploration or a new question
from the main prompt. Earlier groups fold when a new question is taken up.
New questions can replace active labels without erasing the trail. The model
receives bounded, independently resolved prior findings as reference evidence
and the interface links to the steps cited in its response.

**Guided Discovery.** The local interface proposes trace, comparison,
reference-group, and breakdown questions when the retained evidence supports
them. It records which questions the user has explored in the current browser
session. Comparisons retain the active context and show both values. This
is the detailed discovery capability to build on for broader questions where
metrics can constrain the answer.

**2026-12-11 02:36:24 AZT (UTC−07:00) — MILM Feasibility Study: Steps 1–5 complete; structural scores defined over coarse/fine keys, 4-class constructed pairs verified, PERM_TBL profiled for all 14 years, evaluation protocol frozen.**

**Author: Bob (agent session, Dec 11 2026).**

1. **Step 1 (Generalized Resolution Scoring):** `MilmInsight.resolutionStructure` implemented over generic coarse key `C` and fine key `F` without requiring any legacy GL (`02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmInsight.scala`). Verified via pre-written predictions in `MilmInsightSpec.scala` Test 13.
2. **Step 2 (Baseline Freezing):** Peer (`MilmTupleIndex`), Trajectory (`MilmRanker`), Prediction-Failure (`residualFailureScore`), and Resolution (`resolutionStructure`) baselines and exact parameters frozen and documented in `docs/MILM_STRUCTURAL_LOSS_DESIGN.md` §8.3.
3. **Step 3 (Constructed Pair Separation):** Four-class pairwise separation test implemented in `MilmInsightSpec.scala` Test 14. Each scoring class separates its designated pair while other classes rate the cells identically.
4. **Step 4 (Counts-Only Profile):** Pure Scala `MilmCorpusProfile.scala` profiled Gold `PERM_TBL2003.csv`–`PERM_TBL2016.csv` across all 14 years and CAR vendor masters (`VendorMaster_full.csv`, 77,153 rows). Established empirical structural bounds: Cancelled Activity must be 0 for ≥ 27.9% to 37.9% of cells; Instrument Structure can be non-zero for at most ≤ 15.2% to 21.7% of cells.
5. **Step 5 (Evaluation Protocol Frozen):** Pre-registered comparison rules (Spearman rank correlation, top-100 overlap, distinctness null test via within-cell label permutation, non-trivial coverage threshold, held-out survival gain against bootstrap noise) and time split (Calibration FY2003–FY2012, Held-out Evaluation FY2013–FY2016) recorded in `docs/MILM_STRUCTURAL_LOSS_DESIGN.md` §8.5.
6. **Test status:** `sbt "testOnly *Milm*"`: 86 passed, 0 failed, 7 canceled (retained report fixtures).

**2026-12-07 — Model-backed question interpretation.** The primary input checks for label matches
locally. When input needs interpretation, MILM sends it and the confirmed
context to the OpenAI API after a pause, or immediately on Enter. The user can apply a single proposed context or choose among multiple
interpretations. Only choices matching retained tuples are offered. The local lookup and
missing-key paths were exercised. A subsequent minimal request with the
configured key returned HTTP 429 with `credit_balance_exhausted`. The UI
reports exhausted credits separately from ordinary rate limits.

**2026-12-07 — Local MILM prototype verified on the Git fixture.**
The browser rendered 24,618 tuples across eight partitions. The HTTP smoke
test found payroll and FY2036 from a typed phrase, exercised ranked
completions, and reconciled the FY2036 payroll payment selection to 3,684
relationships totaling USD 33,562,087.74. The MILM Scala suites passed 66
tests. Seven legacy live tests were canceled because their older report
directory was unavailable. This is a platform check over copied outputs.

**2026-12-07 — Owner decision on NIGP in AIM.** Use the commodity codes
recorded on Virginia procurement transactions as the source for AIM
grouping, filters and drill-down. Display the recorded code for the
bounded test. Human-readable labels are optional. Publication of a
reusable code-to-label table remains a separate licensing decision.

**2026-12-07 — Retained report inventory.** The 14-year report under
`session-run.tmp/full-synthetic-expanded-20261205/report/` has a PASS
receipt and all five hierarchical AIM CSVs. Its tuple CSV is 204,509,927
bytes. The extract recorded `labels_missing,1`. The `nle` utility writes
the separate dated `aRefNigpCSV.txt` reference. Reporting uses the latest
label per code for `relationships.csv` when the reference is supplied.
`MilmSession.loadFromReport` builds an in-memory tuple index, so start
with a bounded smoke test. This review inspected receipts, headers and
source code. AIM execution and held-back exploration remain open.

**2026-12-05 — AIM stage completed on the 14-year synthetic run.**
AIM1 emitted evidence for all 14 fiscal years. AIM4 executed against
168 months and missed its threshold with one available commodity class.
AIM3 observed only returning vendors and was recorded as unevaluable.
The three-model comparison was outside this run. Evidence is in
`session-run.tmp/full-synthetic-expanded-20261205/aim/`.

**2026-12-05 — Pre-launch AIM cohort check found no valid holdout.**
The committed two-year report matched all 42 party-year feature rows
across the movement, balance and combined tables. Eight commitment
parties were eligible in each year. All eight FY2031 parties returned
in FY2032. FY2032 has no observed successor. The fixture therefore has
one observable prediction year, no negative survival outcomes, and no
separate temporal train and holdout years. The existing comparison runner
uses historical Gold data and earlier ledger fields. No model was fit
and no full run was launched.

**2026-12-05 — Expanded IL reporting handoff passed on the remitter fixture.**
The analytical extract reads committed 39-field SJEs and 45-field monthly
IL partitions in opaque IPID order, alongside dated references. It uses
the IL closing amount for the same posting-coordinate reconciliation and
the stored directional sums for balance features. The balance feature
profile identifies the expanded layout and counts physical IL rows. The
existing per-IPID accumulators and spill reducer remain the materialization
bound. The writer digest is checked against the digest of the analytical
read before the extract completion receipt. The ordinary extract and
reduce passed 1,184 posting-coordinate checks and 672 synthetic
conservation checks. Both streaming ledger digests matched and AIM
directional totals matched the journal to the cent for each IPID.
Thirteen remitter-only parties retained their roles with no vendor
template. This is a reporting handoff fixture. Model runs and full-scale
acceptance remain open.

**2026-12-05 — Prepared remitters reached the expanded ledger.**
The FY2031–FY2032 full-launcher fixture matched all 360 source revenue
events to their prepared remitters and remitter-owned contracts. Both
GL files matched the agency-grain baseline byte for byte, and both
ledger checksum controls passed. The full AIM report extract rejected
the expanded ledger header on the same committed fixture. Its balance
reader still requires the earlier directional ledger schema.

**2026-12-05 — Synthetic remitter identities verified at generation.**
The generation-only launcher emits a dated remitter dimension, a source
locator crosswalk and per-file ordinal streams. The 15-component,
two-year fixture assigned 360 revenue events across seven classes, with
two corporate roles sharing fictional supplier IDs. Annual revenue
controls and all 240 manifest hash checks passed. The previous fixture's
source and contract files were byte-identical after regeneration. Revenue
TTL and contracts still use agency-grain ownership until the prepared
remitter input, contract owner and financial controls switch together.

**2026-12-05 — S3 standalone source names retained with opaque assignments.**
The standalone APA and PO crosswalk retains an observed source label for
master matches and named PO vendors. The bounded merge publishes an
effective-dated named record for a PO vendor absent from the master. Its
inverse-mapped journal and ledger match the legacy replay, and GL is
byte-identical. All 35 focused tests passed. Full-scale acceptance remains
pending.

**2026-12-05 — S3 opaque agency assignment moved into the synthetic corpus path.**
The launcher verifies the source and assignment manifests, preserves
prepared vendor IDs, and assigns agency-grain records before the Scala sort.
In the FY2031–FY2032 generated fixture, 224 pairs reconciled to source lineage,
all 448 journal rows were routable, and both GL files matched legacy output
byte for byte. The dated agency origin record matched as of FY2031 in
expanded reporting. The full-scale synthetic replay and populated payer
and corporate/vendor assignments remain open.

**2026-12-05 — Downloaded APA remitter classes mapped.**
Scala revenue prep now admits the observed corporate estimated-income,
individual income, state employee withholding, and general sales/use
labels alongside existing remitter classes. Year-suffixed estimated-income
labels share a class and retain their distinct source labels in controls.
All 14 focused fixture tests passed. Corporate/vendor overlap, common
opaque remitter assignments, and financial replay remain open.

**2026-12-05 — S3 lookup table reused by fused APA and PO.**
The Phase 1 table is loaded as literal source ID to assigned opaque ID.
The opt-in fused entry point uses it at the historical journal exit and
records the registry hash and validated crosswalks for keys encountered.
The fixture preserved prepared wholly generated keys, the historical GL,
and the combined GL. All 35 focused tests passed. Corpus-scale replay,
non-master dated origin records, and unresolved attribution remain open.

**2026-12-05 — S3 combined APA/PO replay and dated master-vendor output verified.**
The Bash chain `ttl,2p,2m,3,20` runs in opaque mode with a shared Phase 1
registry. Scala validates both producer crosswalks at merge and publishes a
dated vendor master for the observed master vendors. Independent legacy and
opaque fixture runs committed balanced journals and ledgers. Inverse mapping
recovered all six journal rows and six ledger rows (excluding ordinals), and
the GL files were byte-identical. The expanded Scala report consumed the
dated vendor master, exposed both origin attributes, and matched the vendor
as of the fiscal year. Evidence is under
`session-run.tmp/s3-chain-fy2003-20261205/`.

S3 remains partial against the full gate. Non-master dated origin records,
unresolved attribution and corpus tie-out, and fused preparation remain open.
The fixture does not advance partition sizing or establish a cost point.

**2026-12-04 — S3 standalone PO identity increment verified.**
Step `2p` now supports opaque IDs before its existing Scala sort. It verifies
the Phase 1 registry, shares the observed encoding with APA for literal master
or registered keys, and uses a PO namespace for other source IDs. It writes
an inverse crosswalk for each PO output. The focused fixtures compare legacy
and inverse-mapped PO journals and reject duplicate registry entries before
emitting output. The bounded Scala merge fixture groups the shared APA/PO
vendor under one opaque key and reproduces the legacy journal after inverse
mapping. A combined Bash launch, fused preparation, dated vendor
origin records, and the corpus acceptance controls remain open.

**2026-12-04 — S3 standalone APA TTL increment verified on a bounded fixture.**
The opt-in `--identityMode opaque --steps ttl` path rekeys resolved master and
typed fallback IDs before the existing Scala sort and writes a sorted,
collision-checked inverse crosswalk per fiscal year. Existing unresolved keys
are preserved in this increment. The Scala fixture exercises APA expenditure
and revenue, inverse SJE and ledger equality (excluding the ledger ordinal),
and byte-identical GL output. S3 remains partial. PO integration, dated vendor
origin fields, and corpus controls remain open. See the verification audit
register for the test scope and execution path.

**2026-12-03 22:52 AZT (UTC−07:00) — Run 20261203_035700 discarded; AIM reporting path rebuilt and committed (`3995048`); crosswalk and platform probe still not written.**

The corpus run never reached `corpus_end` and the owner deleted its outputs. Nothing AIM-related ran on a finished report. See [`SESSION_HANDOFF.md`](../../../SESSION_HANDOFF.md) (entry 2026-12-03 22:50) for the full state, the build locations and the launch hashes.

- Done and committed: `nle` rewrite (17 files, 8,426 codes, 9,197 dated runs, 37,741 rejected records, 85 s); label lookup in extract (`commodity_description`, `labels_missing`); combine of all five `aim_*` views; append-only spill and sort-then-stream reduce.
- Not done: the eVA crosswalk rewrite (falsifiers not yet run), the A3 platform probe (needs its own gate), `scripts/run_aim.sh`.
- Open decision for the owner: two specs fail because `SortEngine` now orders keys field by field while `CKBViews` and two specs expect the old concatenated order.
- Design reading for the next AIM step uses the salvage in `~/workspace/va_fresh_logs/aim_salvage_20261203_035700/` (old schema).



**2026-12-03 03:36 AZT (UTC−07:00) — MILM reporting views complete. 82 tests pass. Branch milm-reporting-views committed; full corpus run is next.**

All five pre-aggregated MILM view outputs are implemented in `ReportingPass`. `MilmSession.loadFromReport()` replaces the 3.87M-row streaming path at session time. `NigpLabelExtract` (step `nle`) handles label decoration outside the engine path. Architecture gate declared at `tracks/D-experiment/aim/MILM_REPORTING_VIEWS_GATE.md`. Branch `milm-reporting-views` committed at `8cd922e`. Next: merge PR → launch full corpus run → verify five new files appear in REPORT/.

**What was built this session (2026-12-03, session 2):**
- `ReportingPass.scala` — five new MILM hierarchical view outputs at extract time:
  - `aim_summary.csv` — corpus-wide vendor count, spend, top commodity
  - `aim_by_agency.csv` — per-agency totals with compact agency-code set accumulator (~324 codes max)
  - `aim_by_vendor.csv` — per-vendor totals sorted by total_amount desc
  - `aim_tuples.csv` — `(nigpClass, event, agencyName)` cell statistics (32,004 cells from live corpus)
  - `aim_residuals.csv` — per-row anomaly scores relative to cell median
- `MilmTupleIndex.scala` — `buildFromTuples(aimTuplesPath)`: fast index from `aim_tuples.csv` instead of 3.87M-row `relationships.csv`
- `MilmSession.scala` — `loadFromReport(reportPath)`: standard session factory; also fixed `renderBiTable` MatchError (`sliding(2).map` → `collect`)
- `NigpLabelExtract.scala` — new corpus utility (step `nle`): streams raw PO files → `aim_nigp_labels.csv` outside engine sort path
- `LedgerApp.scala` — `nle` step registered
- `MilmSessionSpec.scala` — fixture corrected: training FY2012–2013, scoring FY2014; 16/16 pass
- Architecture gate: `MILM_REPORTING_VIEWS_GATE.md`
- 82/82 tests pass across 6 specs

**Key memory discipline decision:**
Accumulators use `var Long` counters + `HashSet[agencyCode]` (~324 distinct values), never `HashSet[vendorId]` (would blow up at 72K vendors). This was the central design constraint preventing OOM during the `ReportingPass` scan.

**2026-12-03 06:12 AZT (UTC−07:00) — Session complete. MilmSession infrastructure built. Zenodo record 24709912 ready to publish. Next: ReportingPass hierarchical views.**

Session closed. See [December 3 MILM plan](../../../docs/archive/NEXT_SESSION_PLAN_2026-12-03.md) for the full next-session plan.

**What was built this session (2026-12-03):**
- `MilmTupleIndex` — cross-hierarchy joint distribution, `rank` + `rankByResidualFailure` (was `rankWithResidual`; residual prediction-failure, formerly "Kepler"), `residual` field on `TupleObservation`. 13 tests pass.
- `MilmResidualJoin` — one-pass join of `aim_movements.csv` × `aim_balances.csv` → residual prediction-failure input per vendor×year (formerly "Kepler residual").
- `MilmSession` — stateful exploration session with three render modes: `renderBiTable` (Output A — standard BI variance table), `renderAnomalySurface` (Output B — cross-hierarchy anomaly ranking), `renderNarrative` (Output C — typed facts for LLM narration). `complete()` and `completeWithResidual()` for progressive dimension binding.
- `MilmSessionSpec` — 15 fixture tests pass. Live gate deferred (requires `aim_tuples.csv` from next corpus pass).
- `MilmCrossInstrumentRankerSpec` — written but not yet run (live gates require `aim_tuples.csv`).
- Zenodo record 24709912: 18/18 files uploaded (11.41 GB), ready to publish.

**Key architectural decision:**
The session infrastructure exposed that `relationships.csv` (3.87M rows) is too large to load raw at interaction time. The fix is a family of pre-aggregated hierarchical views produced during the corpus pass: `aim_summary.csv`, `aim_by_agency.csv`, `aim_by_vendor.csv`, `aim_tuples.csv`, `aim_residuals.csv`, `aim_nigp_labels.csv`. Design in [December 3 MILM plan](../../../docs/archive/NEXT_SESSION_PLAN_2026-12-03.md).

**2026-12-03 05:31 AZT (UTC−07:00) — Cross-hierarchy tuple index PASS. 346 tests, 0 failed. New finding: Kaveh Ofogh agency = Dillwyn Correctional Center.**

`MilmTupleIndex` and `MilmTupleIndexSpec` added to the `corpus` package. The index reads `relationships.csv` in one streaming pass and builds a joint distribution over `(nigpClass, event, agencyName)` cells — the intersection of the government hierarchy (receiving side: agency) and the procurement hierarchy (supply side: NIGP class). 13 new tests (10 fixture + 2 live gates + 1 construction check). All pass. 346 tests total, 0 failed.

Key results:
- Corpus index: 32,004 distinct `(nigpClass, event, agencyName)` cells from 3.87M relationship rows.
- VDOT construction cell: 8,752 observations, median=$9,701, p95=$7,857,194.
- Kaveh Ofogh (809173805) FY2014: anomaly score $341,098,384 — cell = (94, COMMITMENT, **Dillwyn Correctional Center**).
- Lane Construction (006917504) FY2014: anomaly score $139,675,412 — cell = (91, COMMITMENT, Virginia Dept of Transportation).
- **New finding**: Kaveh Ofogh's agency is Dillwyn Correctional Center (DOC), not `0` (unattributed). Prior analysis read only `aim_movements.csv` which lacks agency breakdown. The tuple index reads `relationships.csv` directly and resolves the actual agency.
- Constructed fixture confirms structural rarity signal: a $200K observation in an absent cell (medical×VDOT) scores $1,200,000 vs. $15,000 for a $490K observation in a 4-observation known cell.

Partial-tuple completion implemented in both directions: `(nigpClass, event) → agencies ranked by p95` and `(agencyName, event) → commodity classes ranked by p95`.

Design rationale in `docs/MILM_DESIGN.md` §"Cross-hierarchy tuple model".

**2026-12-02 16:16 AZT (UTC−07:00) — MILM real-data probe PASS on saved REPORT/. 319 tests, 0 failed.**

`MilmReportProbe` reads `aim_movements.csv` from the saved REPORT/ (stamp 20261202_082648). No new
corpus run dependency. Live gate on Virginia vendor `006917504` (10 years, FY2006–FY2016):
FY2014 ranked #1 (delta +$159.8M, spike from $48M→$208M). Tie-back exact. 319 tests total.
Commit `00efda2`. Corpus run `20261202_154905` still running (slots=4, projected ~2h 30m).

**2026-12-02 15:59 AZT (UTC−07:00) — MILM mechanism check PASS. New corpus run launched (stamp 20261202_154905).**

MILM (Metric-Informed Language Model) first constructed iteration implemented and verified.
Three Scala objects added to the `corpus` package: `MilmFixture`, `MilmRanker`, `MilmDrillDown`.
12 new tests in `MilmFixtureSpec`. 310 tests total, 0 failed.

Mechanism verified:
- Version A (overtime $100→$170, retirement $100→$110): top ranked metric = `OBJ_OVERTIME` ✓
- Version B (overtime $100→$110, retirement $100→$170): top ranked metric = `OBJ_RETIRE` ✓
- Ranked metricId switches correctly between versions ✓
- Detail slice ties back exactly (BigDecimal, no tolerance) to parent MetricRow.current ✓
- 4 training examples all rank the declared dominant objectCode at rank 1 ✓
- Unknown metricId drill-down returns Left (no silent miss) ✓
- Tie-breaking is stable (input order) ✓

New full corpus run launched (PID 86431, stamp `20261202_154905`, slots=4, all three optimizations active).
Expected elapsed ~2h 30m. Prior validated REPORT/ (13GB, stamp 20261202_082648) retained.

**2026-12-02 14:27 AZT (UTC−07:00) — Full corpus run COMPLETE. Stamp 20261202_082648. Elapsed 6h 40m 46s.**

First complete 14-year corpus run with VendorMaster_full.csv (77,153 vendors), RFC4180 parser,
typed instrument schema (PB/IS/IT/CA/RS prefixes), TTL type B.

- `REPORT_COMPLETE` written at 14:27:34. All phases: JE gen ✓ posting ✓ report sort ✓ extract ✓ reduce ✓ combine ✓.
- Root bottleneck: `slots=2` admission defaults caused ~300m of queue wait. Fixed → `slots=4` default.
- Auto-parallelism: `reportWorkers` and `reportSortWidth` now auto-derived from slots.
- Next run projected ~2h 30m. Next session: per-year sort streaming + spill depth investigation.
- Performance data: `$HOME/workspace/va_fresh_logs/corpus_wallclock_20261202_082648.csv`
- Detailed plan: `SESSION_HANDOFF.md` top entry (2026-12-02 14:22 AZT).

**2026-12-01 12:05 AZT (UTC−07:00) — Full corpus run interrupted; output_full clean; re-launch ready.**
Full corpus run (Step 5) launched with VendorMaster_full.csv (77,153 vendors), ttlType B, 4 prep lanes.
FY03 completed all TTL steps (12 expense months + revenue merge) before interrupt. No `.ok` marker committed.
Partial output cleared; `$HOME/workspace/va_fresh_root/output_full/` is empty and ready for re-launch.
290 Scala tests pass. Re-launch command is in `SESSION_HANDOFF.md` (top entry).

**2026-12-01 11:47 AZT (UTC−07:00) — APA CSV parser fix: CSVFormat.RFC4180; 290 tests pass.**
`apaCsv` in `standardizeAndSort.scala` switched from `CSVFormat.DEFAULT` to `CSVFormat.RFC4180`.
Prevents backslash from being treated as an escape character in APA source files; ensures commas
inside quoted fields (e.g. "LAUNDRY & LINEN SERVICES, NEC" in OBJECT_NAME) do not shift
VENDOR_NAME and later columns. This is the production fix for the 23M misidentified rows from
`IDENTITY_AUDIT_FINDINGS_2026-11-14.md §2`. Regression test added to `ApaTtlSpec` (Test 10):
proves that a row with comma-in-object-name is accepted, produces 2 SJE rows, and VendorMaster
lookup resolves ACME CORP correctly from col(6). 290 tests pass (289 baseline + 1 new).
Next: full corpus run with VendorMaster_full.csv + typed instruments + revenue TTL.

**2026-12-01 09:52 AZT (UTC−07:00) — Typed schema + Populations A/B/C implemented; 289 tests pass.**
Typed instrument schema wired into `buildExpensePairs` / `buildRevenuePairs` via
`typedFallbackInstId` (object classes 11/13/14/15 → deterministic `PB`/`IS`/`IT`/`CA` prefixed IDs)
and `typedFallbackRevInstId` (revenue rows → `RS`-prefixed IDs). Both implemented in
`standardizeAndSort.scala` using `StablePartyIdentity.opaque`.
`SyntheticPayrollPrep.scala` (Population A — 15 tests) and `SyntheticRevenuePrep.scala`
(Populations B+C — 12 tests) added to the corpus package. Steps `spp` and `srp` registered
in `LedgerApp.dispatch`. All 289 tests pass (262 baseline + 27 new). No regressions.
Next: APA quote-aware CSV parser fix (Step 4) → full corpus run with VendorMaster + typed instruments + revenue TTL.

**2026-12-01 09:50 AZT (UTC−07:00) — Synthetic source populations designed; three gate declarations written.**
Owner approved three items (2026-12-01): (1) synthetic source populations before vendor work,
(2) typed instrument schema replacing `UNKNOWN_INST` for payroll/allocation/revenue rows,
(3) revenue TTL workload for 17.75M APA revenue rows. Gate documents written:
`SYNTHETIC_SOURCE_POPULATIONS_GATE.md`, `TYPED_INSTRUMENT_SCHEMA_GATE.md`, `REVENUE_TTL_GATE.md`.
Continuation conversations closed (yahoo-style Q&A, wrong design). QILM deferred to after
full corpus rerun. Zenodo upload approved to publish once complete.

**Implementation order:** typed instrument schema → `SyntheticPayrollPrep` → `SyntheticRevenuePrep`
→ APA parser fix → full corpus run with `VendorMaster_full.csv` + revenue TTL → eVA crosswalk v2.

**2026-12-01 08:27 AZT (UTC−07:00) — AIM-v1 engine admission run COMPLETE.**
All 14 financial years (FY31–FY44) and archetype-retention gate passed rc=0.
Build `aim-v1-e4faf2c`, host Intel Mac i7-5557U, AC power, 229 s total wall.
`AimRetentionCheck` CKB pass: 375,634 vendors checked, 0 failures.
`VALIDATION_COMPLETE` written at `session-run.tmp/aim_v1_run_20261201/`.
Per-year: ~53,662 SJEs, ~6,140 GL rows; ~751K SJEs across 14 years (PO-only corpus).
Owner direction recorded: synthetic AIM corpus is an enhancement on top of the Virginia
corpus foundation — the Phase 2 fictional corpus (FY31–44) is the primary AI training
substrate. Next step requires owner decision on how eVA archetype signals connect to
Phase 2 financial outputs for AI training.
See `tracks/D-experiment/aim/AIM_V1_ADMISSION_GATE.md` and `SESSION_HANDOFF.md`.

**2026-12-01 07:58 AZT (UTC−07:00) — AIM-v1 admission gate ready; corpus regenerated for FY31–44.**
`EvaSourcePrep.writeSources` redesigned: vendors now distribute across all 14
target years (FY2031–FY2044) — one row per vendor per year — rather than landing
in whatever real fiscal year each vendor happened to appear in the eVA data
(which concentrated 99.7% of rows in FY2022). Output filenames now match the
pipeline convention (`VA_opendata_FY20YY.txt`, no `AIM_` prefix) so step `2p`
finds them directly by year. Full corpus re-run (168s): 375,732 source rows
(26,838 vendors × 14 years), evenly spread across 14 files, ~26,838 rows each.
213 Scala tests pass.
Admission gate: [`AIM_V1_ADMISSION_GATE.md`](AIM_V1_ADMISSION_GATE.md).
Run driver: [`scripts/run_aim_measured_v1.sh`](../../../scripts/run_aim_measured_v1.sh).
Output at `data/aim_source_prep_v1/`.
Next: freeze build, run disk admission check, then launch with
`bash scripts/run_aim_measured_v1.sh --inputs data/aim_source_prep_v1 ...`

**2026-12-01 00:28 AZT (UTC−07:00) — EvaSourcePrep amendment-signal corrected; corpus ready.**
Two bugs found and fixed in a single session:
1. `normalizeHeader` now strips surrounding double-quotes, so the 2024 eVA file
   (which reverted to pre-2023 `"Entity Code"` quoted style) is processed.
2. Amendment detection replaced: `Line_Total_Change != 0` was wrong (that field
   is a continuous financial delta, non-zero on nearly every row); the correct
   signal is `Order #` carrying a `-V\d+` version suffix (e.g. `PO-001-V3`).
Full corpus re-run (161s): 26,838 vendors assigned, 1,908 excluded, 26,882 source
rows written (prior, single-year-concentrated output — superseded by 2026-12-01
FY31–44 regeneration above).

**2026-12-01 00:07 AZT (UTC−07:00) — EvaSourcePrep implemented.**
`EvaSourcePrep.scala` and `EvaSourcePrepSpec.scala` added to the corpus package
(`02-foundation/va_pipeline/src/main/scala/.../corpus/`). 21 new tests pass;
212 total (191 baseline + 21 new), all pass. The object streams all 12 eVA
procurement files, accumulates per-vendor-year signal stats (Q1 share, amendment
rate, lag trend), assigns each vendor to one of five archetypes per the thresholds
in `EVA_SOURCE_PREP_GATE.md` §5, then writes `eva_source_truth.csv` (sidecar,
never engine-scanned), synthetic tab-delimited PO source records in the existing
raw format (`eva_prep_sources/VA_opendata_AIM_FY{YYYY}.txt`), `prep_metrics.csv`,
and `PREP_COMPLETE`. The existing engine and all prior contracts are unchanged.
Next step: run `EvaSourcePrep.prepare(evaDir, outDir)` against the full 12-year
eVA corpus in `data/external/eva/` and pass the resulting source files to the
existing measured-run pipeline (`run_phase2_measured_v2.sh` or its successor).


**2026-11-30 QILM Phase 2 pilot complete.** The `frozen-language-encoder/
learned-linked-quantity-branch-scorer-v1` protocol ran against 5000 Phase 2
vendor populations (FY2031–FY2035 annual change-step fixture). Native quantity
mean accuracy: **63.78%**; prose 54.62%, text_tuple 49.17%. Mechanism thresholds
not met: native<75% (63.78%), advantage over best text 9.17pp (threshold 10pp).
Both ablation checks pass: quantity-disabled drops 20.5pp, shuffled drops 30.5pp.
Quantity signal is present but the Phase 2 populations are substantially harder
than the synthetic pilot (99.22% native). Evidence at
`data/test_evidence/qilm_phase2_exploration_20261130/` and audit register.
Single Intel Mac replicate; fixture answer-distribution skew and re-balanced
designs are open investigations.

**2026-11-30 QILM replay and graph inspection.** Twelve Scala tests and
four existing model contract tests passed. The offline learned-selector
replay reproduced the prior summary, results and predictions byte for byte:
99.22% typed quantities, 83.33% prose and 77.60% text tuples. A separate
engine-emitted DAG inspection returned the FY2031 vendor total and detail,
traced both parents, refused an unsupported year and exported all three
encodings. Evidence is under `session-run.tmp/qilm-nov30`. The learned
selector replay uses the existing bounded fixture. The assigned-corpus
engineering run remains in progress.

AIM is the identifier prefix for the AI/model evidence tests. C below denotes
the reported concordance/discrimination score; p denotes the statistical test
p-value. Gold refers to verified reference outputs used for comparison.

Updated 2026-11-15. Former Track B2 is a workstream inside the
[primary experiment](../STATUS.md). The owner's broader objective is reusable
conditional exploration of dimensions, measures and learned concepts; earlier
single-task tests remain evidence for their stated tasks. See the
[attributed reflection](../CODEX_REFLECTIONS.md#2026-11-14--native-ai-for-financial-exploration-owners-correction-and-codex-reflection).
Earlier "Phase 1b" wording is historical; current synthetic work is Phase 2.


**2026-12-11 - MILM Feasibility Study plan (Bob, agent session).** The two tests are now the Substrate test (was PostLoss, first) and the Encoding test (was SpotTest). MILM is scoring on the metric, with the score set decided by the data; working classes are prediction-failure, resolution, peer and trajectory. The coded Kepler form is now "residual prediction-failure" (identifiers renamed, behaviour unchanged, 401 tests pass). Start at §8.2 of [`../../../docs/MILM_STRUCTURAL_LOSS_DESIGN.md`](../../../docs/MILM_STRUCTURAL_LOSS_DESIGN.md) and the top entry of [`../../../SESSION_HANDOFF.md`](../../../SESSION_HANDOFF.md). Nothing has run on real data in this phase.

**2026-12-10 (later) - Next focus: MILM structural-loss design (Bob, agent session).** Loss is now PostLoss and Prior is now SpotTest; both kept, PostLoss first. The IL pivot has not been tested in MILM, and the next scan needs views for it. See [`MILM_STRUCTURAL_LOSS_DESIGN.md`](../../../docs/MILM_STRUCTURAL_LOSS_DESIGN.md).

**2026-12-10 - AIM1–5 CLOSED by owner decision (Bob, agent session).** "We're wasting time on AIM. Let's close those
tests and focus our energy elsewhere." Closed means not pursued further. Evidence states are unchanged: AIM1 and AIM3
partially_verified, AIM2 subsumed and never run to its locked protocol, AIM4 never run to its locked STL method, AIM5
verified for its narrow test. The v3 generator gate and run plan are parked. Corpus is real Virginia supplemented by
synthetic data. See [§0 of the separation record](../../../docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md). The entry below is
history.

**2026-12-10 02:55 AZT (UTC-07:00) - AIM redesigned as two tests, separate from CCP (Bob, agent session; owner direction).**
AIM now means two tests: **Loss** (posting is lossy; varies the substrate; structured learner, no LLM) and **Prior**
(language-prior effect; varies the encoding with evidence fixed). The old three-model table mixed them. The substrate
comparison leaves the model test, and AIM2 plus the three-model forecasting task are registered once. CCP results stand as
measured and are not re-run for AIM; AIM gets its own corpus run and receipt. The v2 synthetic corpus cannot carry either test
(vendor churn 0.0%, one agency, one commodity class, no wording signal), so a v3 generator is drafted.
Read [the orienting record](../../../docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md), then the
[v3 gate draft](../../../docs/AIM_GENERATOR_V3_GATE.md) and [run plan draft](../../../docs/AIM_RUN_PLAN.md). Both drafts are
**not approved**; no Scala changed and nothing was run. Virginia exploratory pilots (2026-12-09) are
[exploratory only](../../../data/test_evidence/three_model_exploratory_20261209/structured_summary.json): forecast sMAPE
0.230 vs 0.232 vs naive 0.182, survival C 0.806 to 0.819, LoRA pilots did not learn. Open owner decisions: corpus scale,
reassigned activity, signal strength, thresholds, hardware for the Prior test.

## Evidence and limits

**2026-11-29 03:58:41 AZT (UTC-07:00) - QILM synthetic selector pilot.**
Copilot completed the owner-approved test with Scala-controlled summaries and
local Python model training only. Three-seed mean next-branch accuracy:
prose 83.33%, text tuples 77.60%, native quantities 99.22%. Ablations and a
trained misalignment control support quantity-path use on this fixture.
[Evidence](../../../data/test_evidence/qilm_exploration_20261129/README.md)
includes exact replay and independently reconstructed scores. This is not a
conversational QILM or the historical full three-model experiment. Pattern
family, wording and candidates are fixed; all test cases are now exposed.

2026-11-17: Owner-designated
[CKB architecture-transfer case](../../../docs/REPORTING_CKB_TRANSFER_STUDY.md)
records an AI-assisted reporting implementation failing to transfer available
CKB mechanisms, despite a contrasting fused posting flow. This is a measured
observational case outside the separate Control repository, not a new model
score. Inadequate training is the owner's hypothesis; its causal attribution
remains unknown. A matched improved-architecture rerun is specified before
execution, with correctness equivalence and measurement coverage limits.

2026-11-17: [Allocation feedback and stream evolution](../../../docs/STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md)
describes a proposed reusable engine-backed rule experimentation loop. Unchanged
core preparation may be reused across downstream candidates. Final-rule
verification must compare full receiver bases and allocation results, rather
than denominator totals alone. Three-hour cycles are an owner planning estimate;
the new loop is not implemented or timed. Repeated rule-search loops are
development examples, with separate held-out evaluation required. No AIM run.

| Item | Recorded result and limitation |
|---|---|
| AIM1 | Non-zero count gap across 14 years; partially verified for the specified key/count comparison, not predictive superiority |
| AIM3 | Commitment hold-out C = 0.7527, p = 0.001; walk-forward mean C = 0.7629 |
| AIM3 balance / combined | Matched-split balance C = 0.7683; combined C = 0.7761. Provisional: unresolved fiscal-period handling, one split, no stability check. The old overlapping-split 0.7783 is superseded |
| AIM4 | FAIL under the implemented fourth-quarter-ratio method (2/5); the predeclared seasonal-decomposition method was not run |
| AIM5 | Precision 1.0 for its stated agency-name test; data-quality evidence |
| Three-model experiment | Plan/preparation/Gold checks completed; no trained-model comparison or language-prior effect established |
| Field-label pilot | 512/128/256 examples prepared; 43 preparation tests passed. Training not run after download/training permission was declined |
| QILM exploration selector | Small frozen-language-encoder comparison completed; native 99.22%, prose 83.33%, text tuples 77.60%. Synthetic mechanism evidence only; not full LLM training or broad financial discovery |
| New synthetic inputs | Bounded component reporting completed at `213b20f`; no AI result or corpus-capacity evidence follows |

Sources: [ARM reproduction](../../../data/test_evidence/aim_run_arm64_20261113/),
[Paper 2 assessment](../PAPER2_ASSESSMENT_2026-11-12.md),
[field-label contract](../../../docs/TRAINING_LANGUAGE_PILOT.md), and
[component evidence](../../../data/test_evidence/component_pilot_0304_20261115/README.md).
The [prior B2 status](../../../docs/archive/collaborator_review_2026-11-15/tracks/B2-models/STATUS.md)
retains detailed result paths, decisions and corrections.

## Next work and decisions

**2026-11-18 owner clarification and sharing:** Q2 targets learned prediction of
the next useful financial response with an associated measure, not merely
translation into predefined filters. [Q2 process](Q2_PROCESS.md) logs this
discussion and proposes a 6–10-conversation development pilot before choosing a
training design. Owner requested both OneDrive starter packages be versioned;
see [shared data and launcher](../../../data/q2-development/README.md).
Source baseline `7b0f626`; no model training/scoring or payroll result. Next:
review pilot conversations and exact-versus-predicted response contract. Model
and numerical architecture remain undecided.

Sharing verification: original archives, four split parts, reconstructed gzip,
and all 16 inner starter manifest entries passed checksums. Shared Bash launcher
passed syntax and end-to-end sbt smoke checks, loading 80 cells and exiting 0.

**2026-11-18 ARM explorer launch:** At source commit `7b0f626`, verified the
OneDrive `explorer_20261118_v1` archive against its `SHA256SUMS`, extracted it
locally, and compiled the standalone `02-foundation/va_pipeline` project.
The documented FY2044 vendor loaded 80 report cells and exited cleanly in a
smoke check. Opened the interactive launcher in Terminal; local launcher and
report are in `session-run.tmp/q2-explorer/`. Root sbt launch failed on missing
assembly-plugin symbols; standalone build succeeded. Next: interactive
development exploration; no training or scoring ran and no new decision waits.

**2026-11-18 Q2 exploration started:** The [Q2 process](Q2_PROCESS.md) records
the verbalized versus native tuple comparison, a separate numerical path, and
the first accepted-report interaction. Changing from signed amount to
contributing row count changed the leading agency in a selected FY2044
commitment slice. Amount ranges selected different agencies and an empty range.
The initial placeholder match exposed the need to carry attribution explicitly.
Exploratory exact-data results only. Allocation and reclass are outside the
proposed Phase 2 scope. No training or scoring ran.

**Interactive checkpoint:** The Scala explorer supports filters, rank and range
queries, and paired prose, tuple, and typed-numeric examples. It exported 240
masked development examples from 80 FY2044 cells and exercised a separate
negative expense-payment case. Fresh compilation and ScalaTest reported 165
passed, and the connected identity fixture passed separately. Launch steps, data boundaries, and implications for
the first learned range test are in [Q2 process](Q2_PROCESS.md).

**2026-11-18 Q2 proposal, revised after reading the Codex reflections:** Test
whether one reusable representation supports investigations that change
dimensions, measures, learned concepts, periods and business domains as evidence
emerges. Explore conditional completion with associated metrics and uncertainty.
Score whole held-out inquiry sequences, including unsupported combinations and
revisions under later evidence.
The existing vendor activity predictor is one possible probe of that capability.
Local development inspection found 491,385 combined feature rows across
FY2030–FY2044, of which 269,711 carry the existing matched-eligibility flag.
Delivery and settlement require independent lifecycle evidence. Allocation and
basis feedback remain planned. No evaluation or training ran.

**Owner scope clarification, 2026-11-16:** Current preparation imagines source-data
conditions that might support envisioned AIM functionality. Extensive design of
these new models and their features has not occurred; their eventual architectures
and feature representations remain unknown. The capability matrix is a set of
functional hypotheses, not a completed model/feature design. This qualification
applies to the new work, not a retraction of the separately scoped historical
tests above.

**2026-11-16 owner extension:** New synthetic/AIM design proceeds in parallel
with independent Paper 1/2 editing sessions. See the
[capability and corpus requirements](../../../docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md):
component outputs across historically disconnected sources; later evidence
resolving tentative outputs; temporal recasts, forecasting and risk under temporary
future reference versions; matched source-quality comparisons. Later AIM work is
placed by owner in Papers 5/6, Phase 3, with a possible Paper 5 engine extension.
Status is design_only; no new model, training permission or performance result.
Corpus/model co-design must be disclosed and independently held-out mechanisms
reserved before formal evaluation. Earlier AIM findings above are unchanged.

1. Resolve the `00YY/MM` fiscal-period discrepancy in balance/combined analyses
   before relying on the reported gain; preserve prior evidence. No new Python
   approval is conferred here.
2. Design a shared exploration representation, exact-versus-estimated answer
   contract and held-out question combinations against versioned inputs. Avoid
   exposing synthetic truth/component labels as model features by accident.
3. Produce matched movement/balance inputs in Scala at declared boundaries;
   verify linkage, periods and populations before model comparison. Bounded
   reporting success does not repair the earlier corpus attempt retroactively.
4. Keep the field-label pilot separate from broad model claims. Model/runtime
   selection and capacity remain open; prior declined execution is not resumed
   by this documentation session.

Owner decisions still include D9's target/accounting basis and verbalizer account/
period visibility. D9 does not block the separate vendor-presence field-label pilot.
Use [TODO.md](../../../TODO.md) for remaining actions. Paper revisions proceed
independently through the [member handoff](../MEMBER_REPO_EDITING_PLAN_2026-11-14.md).
