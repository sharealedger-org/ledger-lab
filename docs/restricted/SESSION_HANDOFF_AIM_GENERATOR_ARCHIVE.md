# RESTRICTED: AIM generator handoff entries (moved verbatim from SESSION_HANDOFF.md)

> **CLOSED to AIM development sessions (2026-12-10).** These entries state generator parameters, planted mechanisms,
> truth sidecars and archetype design. See the AIM Blindness Rule in [`AGENTS.md`](../../AGENTS.md). A session that
> builds AIM labels, cases or learners must not read this file. AIM1–5 were closed by owner decision on 2026-12-10, so
> no new AIM work is planned.

Moved 2026-12-10 by Bob (agent session). Text is unchanged; only its location changed. Original order is preserved
within each block, and each block notes its source line range in the pre-move `SESSION_HANDOFF.md` (git HEAD plus
uncommitted edits). A full copy of `SESSION_HANDOFF.md` as it stood before the move is in
[`backups/SESSION_HANDOFF.pre-move-20261210.md`](backups/SESSION_HANDOFF.pre-move-20261210.md).

---


## Block 1: entries dated 2026-12-10 04:02 and 02:46 (was lines 42–216)

## 2026-12-10 04:02 AZT (UTC−07:00) — AIM design approved; plan for the Scala and execution session

**Author: Bob (agent session, Dec 9–10 2026).** Commit `ecc2d52` holds the AIM docs. This entry adds what was decided after
it and the plan for the next session. Read in this order: `docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md`,
`docs/AIM_GENERATOR_V3_GATE.md`, `docs/AIM_RUN_PLAN.md`. **No Scala has been changed. No financial workload has been run.**

### Owner decisions since the 02:46 entry (all 2026-12-10)
1. **Approved:** the v3 generator gate and the run plan, with the proposed structure (12 agencies, 8 commodity classes, 20% null
   vendors, 300 pairs, 40% signalled exits, wording groups) as the starting values. Owner may change numbers before launch.
2. **Reassigned activity: off** for AIM (gate §4.7).
3. **Event-history view approved** in the existing posting-side `5v` pass (gate §4.8). SJE-derived outputs come from posting,
   not reporting. Columns are generic, not tuned to the planted mechanism. Arrival delay is **not** assumed available (no
   available-date column in the SJE); planted patterns use event count, size dispersion and timing only.
4. **Prior test runs on this machine only**, may take hours; proposed 8-hour cap, small encoder with a classification head
   (run plan §7). A null at that scale is not a null for large models; say so in any write-up.
5. **No cut-down calibration run.** The bounded fixture tests the code and controls; one full 14-year run produces the result.
6. **Many view variants in the one posting-side pass**, defined before the run. Marginal cost per view is **not** being
   measured; it only matters near tens of millions of rows, which is useless for training, so keep every view learner-sized.
   Choosing among the views still uses the in-run development/confirmation hash split (run plan §2b) so the reported score is
   not the best of many on the same rows.
7. **Scale is not a worry** for detectability: the data is ours, informed by Virginia and not constrained by it. The risk
   paragraph about detectable effect sizes was removed from the run plan. Disk is not the constraint.
8. **Receipts retained:** 72 small files (576 KB) from six `session-run.tmp` directories are tracked at
   `data/test_evidence/synthetic_run_receipts_20261210/`. The owner is clearing disk (target about 450 GB free, keeping Gold and
   code). I did not delete anything and did not inspect `va_fresh_root/output_full` (136 GB) or `va_control_root` (26 GB).

### Corrections to earlier claims (do not repeat the old numbers)
- The "about 80 minutes whole chain" and "62 s views pass" figures were from the **10,000-component** run (4.8M records read,
  2% of Virginia). Scale reference is run plan §2a: 10,000 components 103 s views wall; 40,000 components 658 s and 57 min corpus
  wall; Virginia 224M records 26 to 34 min views and 2h16m to 3h12m corpus wall.
- `view_vendor_year_survival.csv` rows are vendor-**months** in a monthly run (raw `YYYY/MM` key), not vendor-years. The new
  events view needs its own Virginia fiscal-year key with the monthly profile as columns (gate §4.8).
- The 2026-12-02 Virginia run (`run_20261202_082648`) has a views pass of about 2 hours and no `corpus_end`. Not investigated.

### Plan for the Scala and execution session
Order matters; stop at each gate.
1. **Read first:** `AGENTS.md`, `RESEARCH_ORIENTATION.md`, `STATUS.md`, `tracks/D-experiment/aim/STATUS.md`, the three AIM docs
   above. Confirm the build: `cd 02-foundation/va_pipeline && sbt -batch compile` and the existing tests pass before editing.
2. **Freeze the v2 regression baseline:** record the manifest hashes for a named small v2 fixture so v3 changes can be shown not
   to alter v2 output byte for byte (gate §7.1).
3. **Define the view menu in the gate (§4.8) before coding.** Grains (vendor-year, agency-year, agency-commodity-year),
   horizons (1/2/3 prior years), resolutions (annual, quarterly, 12-month profile), compact and wide column sets, amount
   bucketing (raw, log, rank), eligibility and split flag columns. Owner reviews the list. Every view stays learner-sized.
4. **Implement the generator** (`02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/`):
   new `AimStructureV3.scala`; widen the variability check at `PhaseTwoCorpus.scala` line 28; vendor entry and exit at line
   86; agency, fund, program, commodity class and wording at lines 224 to 228; active-component weights in
   `PhaseTwoCalibration.scala` lines 45 to 72 and `PhaseTwoLifecycle.scala` lines 43 to 108; reference-bundle rows in
   `SyntheticReferenceBundle.scala`. Truth sidecars under `private/aim_truth_v3/` only. v2 behaviour must not change.
5. **Implement the views** in `CKBViews.scala` (`closeGroup` line 310, `VendorYearAcc` line 150), using Virginia fiscal year for
   the year key. Extend `CKBViewsSpec.scala`. Row-count control against the existing vendor-year view.
6. **Tests:** add specs for every gate §7 control. Add the five must-fail cases (run plan §4: F1 pair totals off by 0.01; F2 unknown
   agency; F3 budget off by one cent; F4 truth file in an engine path; F5 v2 seed change).
7. **Fixture `aim-v3-fixture-1`:** run positive and must-fail; record the pass-plan comparison and stage times. **Stop and show the
   owner the receipt before the full launch.**
8. **Owner confirms before launch:** component count (recommended 40,000), the proposed thresholds in run plan §6 and §7, the 8-hour
   Prior cap, the 70/30 vendor split. Disk must be cleaned first.
9. **Full run:** generation, then the existing engine and posting-side views. Reporting is **not required** for AIM (run plan §2),
   but confirm per script which paths each AIM Python script reads. Start Loss analysis as soon as views commit.
10. **Loss test first** (no language model), then the Prior learnability and step-time check, then the Prior arms within the cap.
11. **Update** the track pages and audit register with results. Register AIM2 once. Timestamp every entry from the clock.

### Still open
- Exact scale (component count) and the proposed numbers above.
- The final view menu (step 3).
- Python scripts for AIM selection and the Prior arms are not written. Python approval covers post-engine work only; describe each
  script to the owner before writing it, per AGENTS.md.
- The `AIM_RETAINED_OUTPUTS_ASSESSMENT.md` link in `tracks/D-experiment/aim/STATUS.md` is broken (pre-existing).

### Uncommitted at the time of this entry
The run plan edits above and this entry. Everything before them is in `ecc2d52`. Six older commits in `ledger-lab` are not pushed.

## 2026-12-10 02:46 AZT (UTC−07:00) — AIM reframed as two tests, separated from CCP; generator redesign next

**Author: Bob (agent session, Dec 9–10 2026).** Orienting record:
[`docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](../../docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md). Read it first. No Scala
was changed. Nothing is committed. No financial workload was launched.

### Owner decisions this session
1. AIM is **two tests** (working names Loss and Prior; rename freely). Loss = posting is lossy (varies substrate,
   needs no LLM). Prior = "See Spot Run" language-prior effect (varies learner/encoding, substrate fixed; this is
   the Q2 encoding comparison). The old three-model table mixes them.
2. **CCP is separate from AIM.** CCP results stand as measured and are not re-run for AIM. AIM gets its own
   corpus run and receipt. The ledger layout changed after the November CCP runs (Gold ledger 31 columns,
   current synthetic ledger 45), so the two are not comparable.
3. Python is approved for AIM post-engine work (2026-12-09). Disk space is not a constraint (owner will clean up).
4. The synthetic generator may be changed freely for AIM, under the architecture gate. AIM rules may be
   re-declared to fit what is tested. The substrate (GL vs IL) comparison leaves the model test.
5. AIM2 and the three-model forecasting task are one test; register it once.

### Update 2026-12-10 02:57 AZT (Bob): items 1–4 below are now written, as drafts
`docs/AIM_GENERATOR_V3_GATE.md` and `docs/AIM_RUN_PLAN.md` exist (**DRAFT, not approved**, nothing run, no Scala changed).
The Q2 revision entry is at the end of `tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md`. Pages updated: `STATUS.md`
pointer, `tracks/D-experiment/STATUS.md`, `tracks/D-experiment/aim/STATUS.md`, `docs/THREE_MODEL_EXPERIMENT_PLAN.md`
(marked partly superseded), `docs/CURRENT_RESULTS.md` section 6, and a new audit register entry. **Still open: item 5
(owner decisions), plus owner approval of both drafts.** The run plan also proposes starting AIM stage 5 after the corpus
engine and not after reporting (needs owner approval). Reference timings in the run plan: engine 18 min measured; generation
about 28 min and reporting about 21 min from file mtimes (approximate).

### Do we have the plan elements? Partly. (original list, kept for the record)
**Have:** the two-test framing; CCP separation; measured reasons the synthetic corpus cannot carry either test;
the generator facts below; exploratory Virginia results; protocol principles from Q2 (identical evidence across
arms, same rows and split, paired cluster bootstrap, test-time quantity-shuffle ablation, trained-capacity control,
thresholds fixed before running).

**Missing, in order:**
1. `docs/AIM_GENERATOR_V3_GATE.md` (not written; the record page says so). Must declare: what is planted and how
   much (vendor entry/exit with a declared lifecycle distribution; pre-exit pattern for a declared share of
   exiters; several agencies with different base levels and growth; several commodity classes with a planted
   link from this year's mix to next year's spend; no-signal control groups; **Loss** planted cases = pairs with
   identical posted totals and different future from event history; **Prior** planted wording = vendor names or
   descriptions with a false signal and no link to the outcome); truth sidecars under a private path never read
   by an engine or model; controls (annual envelope per family must still tie, SJE and ledger balance); row
   counts; lineage; that `component-variability-v2` output is unchanged.
2. `docs/AIM_RUN_PLAN.md` (not written): pass plan and critical path for one 14-year AIM run, launch gate, a named
   bounded fixture including a case that must fail, receipt contents, and the model protocol with predeclared
   thresholds for Loss (structured learner, balances vs events, planted cases) and Prior (identical evidence in
   prose / labeled tuples with numbers as text / native typed numbers; ablations; capacity control).
3. A Q2 revision entry (not written): two tests, drop substrate from the model test, forecasting registered once,
   thresholds re-declared on the new corpus. Q2 log is `tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md`.
4. Page updates not yet done: root `STATUS.md` (pointer added), `tracks/D-experiment/STATUS.md`,
   `tracks/D-experiment/aim/STATUS.md`, `docs/THREE_MODEL_EXPERIMENT_PLAN.md` (mark as superseded in part),
   `docs/CURRENT_RESULTS.md` section 6, audit register entry for the exploratory results.
5. Owner decisions still open: scale of the v3 corpus (components, agencies, commodity classes); whether to also
   include the reassigned-activity path; how much planted signal; LLM hardware for Prior (this Intel Mac with
   2 cores cannot train the LoRA arms usefully; the 0.6B pilot did not learn).

### Generator facts already established (so the next session need not re-read)
Files in `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/`:
- `PhaseTwoCorpus.scala` line 86: every component gets a context for every fiscal year, so churn is 0.0% by
  construction. Line 61/72: vendors = (components+1)/2; component i maps to vendor (i+1)/2 (two components per
  vendor). Lines 224/226/228 hard-code `SIMULATED AGENCY`, `SIMULATED FUND`, `SIMULATED PROGRAM` and NIGP
  `06000`; PO vendor name is `Fictional Supplier <id>`, description `Fictional services`. Line 28 requires the
  config `variability` value to equal `ComponentVariability.Version`; a v3 profile needs that check widened.
- `ComponentVariability.scala`: `Version="component-variability-v2"` is mixed into every hash; v2 already varies
  event count (gamma-Poisson), amounts (log-normal), month (seasonal profile) and arrival delay. It has no
  lifecycle, agency or commodity structure.
- `PhaseTwoCalibration.scala` lines 45–72: annual totals per family (from `annual-calibration.csv`, 2 families ×
  14 years) are divided across all components by weight; the denominator sums every component. An inactive
  component needs weight zero in a year without breaking the remainder logic and the `require` bounds.
- `PhaseTwoCheck.scala` line 35: annual envelope per (year, family) must equal the budget exactly. Planted
  structure must redistribute amounts, not create them.
- `PhaseTwoLifecycle.scala` lines 43–108: also loops every component and year (contexts, proposals, outcomes);
  needs the same activity rule.
- Agency reference: the synthetic `aRefAgencyCSV.txt` has one row (`101,101,SIMULATED AGENCY`).
  `standardizeAndSort.scala` line 1206/1295 maps agency name to key through that file; an unknown name maps to
  `"0"`. `SyntheticReferenceBundle.scala` builds the synthetic reference files. Multiple agencies need rows
  there and in the agency/fund/program references.
- Truth precedent: `private/event_truth.csv` is written by the generator (line 206) and kept out of engine paths.
- Last synthetic corpus run (`session-run.tmp/full-synthetic-expanded-20261205/`, 35 GB, 10,000 components,
  seed `phase2-v1`, 2031–2044): corpus phase wall clock 12:39:29 to 12:57:45 (about 18 minutes, 4 lanes). That is
  the corpus engine phase only; generation and reporting times were not checked.

### Exploratory results (Virginia Gold data; not Q2 evidence)
Preserved in `data/test_evidence/three_model_exploratory_20261209/` (results CSV and summary, both LoRA pilots'
`result.json` and predictions, `sha_check.txt` showing 32 of 32 Gold files matching the manifest, pip freeze).
Forecast sMAPE: posted-GL features 0.230, same features from LDGR 0.232 (control), LDGR plus vendor composition
0.238, naive last-year 0.182. Survival C: IL balance features 0.806, plus event-sequence features 0.819 (+0.013),
fiscal-year-only 0.500. LoRA pilots failed to learn (sMAPE 0.94 GL, 1.45 LDGR, different rows, unpaired). These
used a different fiscal-year rule from the older AIM3 scripts, so are not comparable with
`AIM3_balance_baseline.csv`. AIM2 has never been run under its locked protocol.

### Uncommitted files and environment
- New, uncommitted: `docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md`, `scripts/three_model_features.py`,
  `scripts/three_model_structured.py`, `scripts/three_model_lora.py`, `data/test_evidence/three_model_exploratory_20261209/`.
  The scripts were written under the Python approval for the exploratory run; reuse needs the new designs.
  `three_model_lora.py` reads the Virginia Gold set and its task (agency amount as text) was a poor fit.
- Python 3.10 venv with torch 2.2.2, transformers 4.51.3, peft, scikit-learn: `~/workspace/three_model_env/`
  (outside the repo). Model cache `~/workspace/three_model_env/hf` holds `Qwen/Qwen3-0.6B-Base` (Apache 2.0,
  July 2025). Raw run outputs are under `~/workspace/three_model_env/out/`. LightGBM was dropped (needs libomp).

### Next session
Write the generator gate declaration, then the run plan; get owner approval; then code under the gate. Do not
launch a corpus run before the launch gate in `AGENTS.md` is satisfied.



---

## Block 2: entries dated 2026-12-01 09:52 and 09:50, synthetic populations (was lines 1709–1876)

## 2026-12-01 09:52 AZT (UTC−07:00) — Synthetic data gen: typed schema + Populations A, B, C implemented

**Author:** Bob (agent session)

### What completed this session

Three gate items implemented back-to-back:

1. **Typed instrument schema** (`standardizeAndSort.scala`):
   - `typedFallbackInstId` resolves object class 11→`PAYROLL_BATCH` (prefix `PB`), 14→`INT_TRANSFER` (IT), 15→`COST_ALLOC` (CA), 13→`INT_SUPPLIES` (IS) via `StablePartyIdentity.opaque`.
   - `typedFallbackRevInstId` resolves every revenue row that misses VendorMaster to a deterministic `RS`-prefixed instID keyed on `agency + "|" + sourceKey`.
   - Both wired into `buildExpensePairs` and `buildRevenuePairs`; `UNKNOWN_INST` is now a true last resort.

2. **`SyntheticPayrollPrep.scala`** (Population A — synthetic employees):
   - Streams real APA expenditure CSVs; identifies payroll batch rows via VENDOR_NAME prefix.
   - `aggregateBatches`: groups by AGENCY × OBJ_2DIGIT × MONTH.
   - `decomposeBatch`: splits batch total into N synthetic employee rows; amounts sum to batch total (tolerance 0.01).
   - `assignArchetype`: SEASONALITY (fiscal Q1 hire slot), FRICTION (correction-ref voucher), NO_LOSS (steady).
   - `writeSources`: emits APA expenditure CSV (`VA_APA_EXP_SYNTHETIC_FY{YYYY}.csv`), one per year.
   - `writeEmployeeTruth`: sidecar (`employee_truth.csv`) — never engine-scanned.
   - Hard control: sum(employee amounts) per batch key = real batch total.
   - Step `spp` registered in `LedgerApp.dispatch`.

3. **`SyntheticRevenuePrep.scala`** (Populations B + C — tax remitters and deed transactors):
   - Streams real APA revenue CSVs; filters to 6 high-signal SOURCE instruments (EWT, estimated income, motor vehicle, deeds of conveyance, recording deeds, deeds of trust).
   - `aggregateRevenueBatches`: groups by AGENCY × SOURCE × MONTH.
   - `decomposeBatch`: splits aggregate into N synthetic remitters; amounts sum exactly.
   - `assignArchetype`: SEASONALITY (deed-Q1, EWT-summer), FRICTION (amendment-month slot), NO_LOSS (steady).
   - `writeSources`: APA revenue CSV (`VA_APA_REV_SYNTHETIC_FY{YYYY}.csv`), one per year.
   - `writeTruth`: sidecar (`remitter_truth.csv`).
   - Step `srp` registered in `LedgerApp.dispatch`.

**Tests: 289 pass** (262 baseline + 27 new). No regressions.

New test classes:
- `SyntheticPayrollPrepSpec.scala` — 15 tests
- `SyntheticRevenuePrepSpec.scala` — 12 tests

### What to do next (ordered)

**Step 4 — APA quote-aware CSV parser fix:**
23M rows in APA expenditure files have misidentified VENDOR_NAME due to comma inside a
quoted field shifting columns. Fix `apaTTL` to use proper RFC-4180 parsing.
Gate: `docs/IDENTITY_AUDIT_FINDINGS_2026-11-14.md`

**Step 5 — Full corpus run with new VendorMaster + typed instruments + revenue TTL:**
```bash
bash scripts/run_full_corpus.sh \
  --root "$HOME/workspace/va_fresh_root" \
  --vendorMaster "$(pwd)/data/VendorMaster_full.csv" \
  --ttlType B \
  --reportWorkers 3 \
  --noDashboard
```

**Step 6 — Re-run eVA crosswalk with pipeline VendorMaster.**

### Key paths for next session

| Path | Description |
|---|---|
| `02-foundation/va_pipeline/src/main/scala/.../corpus/SyntheticPayrollPrep.scala` | Population A — employees |
| `02-foundation/va_pipeline/src/main/scala/.../corpus/SyntheticRevenuePrep.scala` | Populations B+C — tax remitters, deed transactors |
| `02-foundation/va_pipeline/src/main/scala/.../ledger/standardizeAndSort.scala` | `typedFallbackInstId`, `typedFallbackRevInstId`, `buildExpensePairs`, `buildRevenuePairs` |
| `tracks/D-experiment/aim/SYNTHETIC_SOURCE_POPULATIONS_GATE.md` | Full gate spec |
| `tracks/D-experiment/aim/TYPED_INSTRUMENT_SCHEMA_GATE.md` | TTL typed fallback gate |
| `tracks/D-experiment/aim/REVENUE_TTL_GATE.md` | Revenue path gate |
| `LedgerApp.dispatch` steps `spp`, `srp` | CLI entry points for the two new corpus preps |

---

## 2026-12-01 09:50 AZT (UTC−07:00) — Synthetic source populations designed; do before vendor work

**Author:** Bob (agent session)

### What completed this session

Three architectural decisions made by owner (2026-12-01):

1. **Synthetic source populations before vendor work.** Three new Scala corpus preparation
   components will decompose real posted data into synthetic source events, anchored to real
   control totals. These run before the full corpus rerun with `VendorMaster_full.csv`.

2. **Typed instrument schema.** The TTL `UNKNOWN_INST` fallback is replaced with typed,
   deterministic instrument IDs for PERSONAL SERVICES (payroll batches), COST_ALLOC
   (usages/cost allocations), INT_TRANSFER (journal vouchers), and revenue-source rows.
   This splits the 185M-row `0000000000` group into bounded typed groups.

3. **Revenue TTL workload approved.** 17.75M APA revenue rows run through the existing TTL
   path for all 14 fiscal years. Adds `REV*` accounts to GL/LDGR. D9 (net income) becomes
   computable from real corpus data.

**Three gate declarations written:**
- [`SYNTHETIC_SOURCE_POPULATIONS_GATE.md`](../../tracks/D-experiment/aim/SYNTHETIC_SOURCE_POPULATIONS_GATE.md)
- [`TYPED_INSTRUMENT_SCHEMA_GATE.md`](../../tracks/D-experiment/aim/TYPED_INSTRUMENT_SCHEMA_GATE.md)
- [`REVENUE_TTL_GATE.md`](../../tracks/D-experiment/aim/REVENUE_TTL_GATE.md)

**Other decisions recorded:**
- Continuation conversations closed — yahoo-style Q&A is not the right training data design.
  8 development examples in `data/q2-development/continuation_conversations_v1/` are
  retained as evidence only.
- QILM Phase 2 follow-on deferred until after full corpus reporting rerun.
- Zenodo upload approved to publish once 18/18 files confirm (upload running, PID 38801,
  on file 1/18 as of 09:24 AZT).

### What to do next (ordered)

**Step 1 — Typed instrument schema (Scala, no new tests framework needed):**
Add `typedFallbackInstId` helper to `standardizeAndSort.scala`. When VENDOR_NAME lookup
misses and OBJECT_NAME 2-digit code is in {11, 14, 15} or recType=R, generate a
deterministic instID via `StablePartyIdentity.opaque` instead of `UNKNOWN_INST`.
Gate: `tracks/D-experiment/aim/TYPED_INSTRUMENT_SCHEMA_GATE.md`

**Step 2 — `SyntheticPayrollPrep.scala` (corpus package):**
Streams real APA expenditure files, finds rows where VENDOR_NAME ∈ {"Payroll", "payroll",
"STRAIGHT TIME", "Wages", "WAGES"}. Groups by AGENCY × OBJECT_NAME × VOUCHER_NUMBER.
For each group, decomposes the batch total into N synthetic employee source records (N
derived from object class and plausible salary bands). Assigns archetypes (SEASONALITY =
seasonal hire/term pattern, FRICTION = prior-period correction, NO_LOSS = steady employee).
Writes APA expenditure format CSV keyed on synthetic employee IDs.
Control: sum of synthetic records per AGENCY × OBJECT_2DIGIT × MONTH = real batch total.
Gate: `SYNTHETIC_SOURCE_POPULATIONS_GATE.md`

**Step 3 — `SyntheticRevenuePrep.scala` (corpus package):**
Streams real APA revenue files. Targets four high-signal SOURCE values:
  - EMPLOYER WITHHOLDING TAXES (payroll frequency signal)
  - ESTIMATED INCOME TAX (quarterly filing signal)
  - MOTOR VEHICLE RENTAL TAX (summer seasonality)
  - DEEDS OF CONVEYANCE / RECORDING DEEDS & CONTRACTS (real estate cycles)
Decomposes daily/monthly aggregates into synthetic remitter source records in APA revenue
format. Each remitter gets a stable synthetic payer ID; archetype assigned from remittance
pattern across years.
Control: sum of synthetic records per SOURCE × MONTH = real aggregate.
Gate: `SYNTHETIC_SOURCE_POPULATIONS_GATE.md`

**Step 4 — APA quote-aware CSV parser fix:**
23M rows in APA expenditure files have misidentified VENDOR_NAME due to comma inside a
quoted field shifting columns. Fix `apaTTL` to use proper RFC-4180 parsing.
Gate: `docs/IDENTITY_AUDIT_FINDINGS_2026-11-14.md`

**Step 5 — Full corpus run with new VendorMaster + typed instruments + revenue TTL:**
```bash
bash scripts/run_full_corpus.sh \
  --root "$HOME/workspace/va_fresh_root" \
  --vendorMaster "$(pwd)/data/VendorMaster_full.csv" \
  --ttlType B \   # expenditure + revenue
  --reportWorkers 3 \
  --noDashboard
```

**Step 6 — Re-run eVA crosswalk with pipeline VendorMaster.**

### Key paths for next session

| Path | Description |
|---|---|
| `tracks/D-experiment/aim/SYNTHETIC_SOURCE_POPULATIONS_GATE.md` | Full gate: employees, tax remitters, deed transactors |
| `tracks/D-experiment/aim/TYPED_INSTRUMENT_SCHEMA_GATE.md` | TTL typed fallback for 185M unattributed rows |
| `tracks/D-experiment/aim/REVENUE_TTL_GATE.md` | Revenue path gate |
| `02-foundation/va_pipeline/src/main/scala/.../ledger/standardizeAndSort.scala` | TTL implementation — `buildExpensePairs`, `buildRevenuePairs` |
| `02-foundation/va_pipeline/src/main/scala/.../corpus/StablePartyIdentity.scala` | `opaque()` for deterministic synthetic IDs |
| `VARawFiles/FY {year} Expenditure/*.csv` | Real payroll anchor data |
| `VARawFiles/FY {year} Revenue/*.csv` | Real revenue anchor data |
| `data/aRefObjectCSV.txt` | 2-digit object code hierarchy (471 rows) |
| `data/aRefSourceCSV.txt` | Revenue source taxonomy (2,258 rows) |

---


---

## Block 3: entries dated 2026-12-01 09:05 back to 2026-11-30 14:44, eVA crosswalk, EvaSourcePrep, archetypes, corpus redesign (was lines 1945–2947)

## 2026-12-01 09:05 AZT (UTC−07:00) (TRACK D / AIM): eVA→VA vendor ID crosswalk implemented

**Author:** Bob (agent session)

### What completed this session

Gap 2 from `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md` is addressed:
`EvaCrosswalk.scala` (Scala engine, `02-foundation/va_pipeline/.../corpus/`) implements
the eVA entity ID → Virginia vendor ID crosswalk via normalized-name matching.

**Strategy:** normalize vendor names on both sides (uppercase, strip legal suffixes
INC/LLC/CORP/LTD/CO/CORPORATION/INCORPORATED/LP/LLP/PC/PLLC, strip non-alphanumeric
characters, collapse whitespace), then find exact normalized-name matches.

**New files:**
- `02-foundation/va_pipeline/src/main/scala/.../corpus/EvaCrosswalk.scala` — engine
- `02-foundation/va_pipeline/src/test/scala/.../corpus/EvaCrosswalkSpec.scala` — 25 tests
- `scripts/run_eva_crosswalk.sh` — launcher
- `data/eva_crosswalk_v1/` — first run output (fixture VendorMaster, 1,248 entries)

**Test run result:**
- 128,170 unique eVA IDs (all eVA procurement data 2016–2027)
- 1,462 matched / 126,708 unmatched — 1.14% match rate
- Low rate is expected: the development VendorMaster has only 1,248 fixture entries,
  not the full 98,865-vendor production master from the financial pipeline
- 249 Scala tests pass (25 new); gate: `data/eva_crosswalk_v1/CROSSWALK_COMPLETE`

**What is NOT yet done:**
- Full-rate crosswalk against the pipeline-generated VendorMaster (98,865 vendors)
  — requires the next full corpus reporting pass to produce that file first
- The crosswalk does not yet bridge eVA archetypes into the three-model experiment;
  that join is a downstream step once the full-rate crosswalk exists

### What to do next

1. After the next full corpus reporting pass generates the full VendorMaster:
   ```
   bash scripts/run_eva_crosswalk.sh \
     --evaDir  /path/to/eVA_opendata \
     --master  <pipeline_output>/VendorMaster.csv \
     --out     data/eva_crosswalk_v2
   ```
2. The resulting `eva_crosswalk_v2/eva_crosswalk.csv` can join `eva_source_truth.csv`
   (archetype) to the full corpus SJEs (vendor ID), enabling the three-model experiment
   to use eVA behavioral archetypes as enrichment dimensions.

### Key paths

| Path | Description |
|---|---|
| `02-foundation/va_pipeline/src/main/scala/.../corpus/EvaCrosswalk.scala` | Crosswalk engine |
| `02-foundation/va_pipeline/src/test/scala/.../corpus/EvaCrosswalkSpec.scala` | 25 unit tests |
| `scripts/run_eva_crosswalk.sh` | Launcher script |
| `data/eva_crosswalk_v1/eva_crosswalk.csv` | First run output (fixture master, 1.14% match) |
| `data/eva_crosswalk_v1/CROSSWALK_COMPLETE` | Gate marker |
| `data/aim_source_prep_v1/eva_source_truth.csv` | Archetypes (26,838 vendors) |

---

## 2026-12-01 08:41 AZT (UTC−07:00) — SOURCE DATA GAPS IDENTIFIED: READ FIRST

**Author:** Bob (agent session). Full analysis: [`docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md`](../../docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md)

Three gaps identified today that have been present for weeks and affect all AI work:

1. **Fund/Object/Program/Source reference tables are empty** (`va_fresh_root/aRef{Fund,Object,Program,Source}CSV.txt` — all 0 rows). Every corpus run to date has unresolved dimension codes. The real reference tables are in Zenodo record 24709912 (currently uploading). Populate `data/` once published, then rerun reporting on the full corpus.

2. **eVA vendor IDs (C1000, C10021…) do not match VA corpus vendor IDs (004321519…)** — different identifier systems. The 26,838 behavioral archetypes in `data/aim_source_prep_v1/eva_source_truth.csv` cannot be joined to the 100M-record Virginia corpus without a crosswalk. That crosswalk does not exist.

3. **The three-model experiment (the core Paper 2 claim) has never been run.** 224M SJEs, verified, Gold-archived, sitting on disk — no model has been trained. The AIM-v1 run completed today is a signal-verification fixture (751K rows, synthetic, disconnected from the real corpus) — not training data.

**Priority order for next session:**
1. Complete Zenodo upload → download reference tables → rerun full corpus reporting with enriched dimensions
2. Investigate eVA→VA vendor ID crosswalk (Entity Code + vendor name/tax ID matching)
3. Run the three-model experiment on the full Virginia corpus

---


## 2026-12-01 08:27 AZT (UTC−07:00) (TRACK D / AIM): AIM-v1 engine admission run COMPLETE

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01, session 7)

AIM-v1 engine admission run completed. All 14 financial years and archetype-retention
gate passed. Three bugs found and fixed during launch:

1. **Bash 3.2 `sort_pids[@]` unbound-variable** in `run_aim_measured_v1.sh` (same
   class as the `72a604a` fix in `run_phase2_measured_v2.sh`).
2. **Wrong step list** — `ttl,2p,2m,3,20,21` fails because AIM corpus has no
   expenditure files; `2m` falls back to expecting a nonexistent `SortedJEFY{yy}q1exp.csv`.
   Corrected to `2p,3,20,21` (PO-only path; step 3 reads PO file via one-read rule).
3. **`run_phase2_validation.sh` does not support `--aimRun`** — requires Phase 2
   synthetic corpus control files (`source_lineage.csv`, `config.csv`) not present for AIM.
   Fixed by writing `AimRetentionCheck.scala` — a proper Scala CKB streaming pass that
   side-loads `eva_source_truth.csv` and checks archetype-retention thresholds directly.

**Run result (`session-run.tmp/aim_v1_run_20261201/`):**
- Build: `aim-v1-e4faf2c` (commit `e4faf2c`)
- Host: Intel Mac i7-5557U 3.1 GHz, 4 CPU, 16 GiB, AC power
- All 14 financial years rc=0 (FY31–FY44); all 14 report sorts rc=0
- `AimRetentionCheck`: 375,634 vendors checked, **0 failures**
- `VALIDATION_COMPLETE` written
- Total wall: 229 s (3.8 min)
- Per-year SJEs: ~53,662; GL rows: ~6,140; total SJEs across 14 years: ~751K

**New Scala:** `AimRetentionCheck.scala` — CKB streaming archetype-retention gate.
11 new tests; 224 total baseline pass, 3 canceled unchanged.

### Owner note

The AIM-v1 corpus is PO-only (one synthetic PO per vendor per year, signal-encoded).
Owner direction: the synthetic is an *enhancement* on top of the Virginia corpus foundation,
not a replacement. The Phase 2 fictional corpus (FY31–44, 2.4M sources) is the primary
financial substrate for AI training; AIM adds real eVA vendor behavioral archetypes on top.
Next step requires owner decision: how the eVA archetype signals connect to the Phase 2
financial outputs for AI training (see open TODO item "AIM engine admission gate").

### Key paths
- Run output: `session-run.tmp/aim_v1_run_20261201/`
- Validation: `session-run.tmp/aim_v1_run_20261201/validation/RETENTION_CHECK_COMPLETE`
- Completion marker: `session-run.tmp/aim_v1_run_20261201/VALIDATION_COMPLETE`
- Gate: `tracks/D-experiment/aim/AIM_V1_ADMISSION_GATE.md`
- Check: `02-foundation/va_pipeline/src/main/scala/.../corpus/AimRetentionCheck.scala`

---


## 2026-12-01 07:58 AZT (UTC−07:00) (TRACK D / AIM): AIM-v1 admission gate ready; corpus FY31–44

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01, session 6)

Identified and fixed two structural problems in the prepared AIM corpus, then wrote
the admission gate and run driver.

**Problems found:**
1. **Filename prefix mismatch.** `EvaSourcePrep` was writing `VA_opendata_AIM_FY{YY}.txt`
   but the pipeline's step 2p looks for `VA_opendata_FY20{YY}.txt` (no `AIM_` prefix).
2. **Year concentration.** 99.7% of rows were in FY2022 because `writeSources` was
   emitting one row per vendor per *real eVA fiscal year* — most vendors only appeared
   in the 2021/2022 eVA data. Result: 26,882 rows in FY2022, single digits elsewhere.

**Fixes applied to `EvaSourcePrep.writeSources`:**
- Output filenames now match pipeline convention: `VA_opendata_FY20{YY}.txt`
- Added `targetYears: Seq[Int] = DefaultTargetYears` parameter (default: `2031 to 2044`)
- Each vendor now emits one row per target year (not per observed eVA year), so
  the full corpus is spread evenly: 26,838 vendors × 14 years = 375,732 rows
- Archetype signal encoding uses the synthetic target year for date/PO-number placement
- 213 Scala tests pass unchanged

**Corpus regenerated (168s):**
- `data/aim_source_prep_v1/` regenerated: 375,732 rows, 14 files, ~26,838 rows each
- Files: `VA_opendata_FY2031.txt` … `VA_opendata_FY2044.txt`

**New files:**
- `tracks/D-experiment/aim/AIM_V1_ADMISSION_GATE.md` — gate declaration
- `scripts/run_aim_measured_v1.sh` — AIM pipeline driver (FY31–44, no Phase 2 synthetic validation)

### What to do next

**Before launching the run:**
1. Freeze the build:
   ```bash
   mkdir -p session-run.tmp/frozen_build_aim_v1
   cd 02-foundation/va_pipeline
   sbt "export runtime:fullClasspath" | tail -1 \
     > ../../session-run.tmp/frozen_build_aim_v1/classpath.txt
   echo "aim-v1-$(git rev-parse HEAD)" \
     > ../../session-run.tmp/frozen_build_aim_v1/BUILD_ID
   ```
2. Check disk (need ≥ 40 GiB free):
   ```bash
   df -Pk . | awk 'NR==2 {printf "%.1f GiB free\n", $4/1024/1024}'
   ```
3. Launch:
   ```bash
   bash scripts/run_aim_measured_v1.sh \
     --inputs data/aim_source_prep_v1 \
     --frozen session-run.tmp/frozen_build_aim_v1 \
     --out    session-run.tmp/aim_v1_run_$(date +%Y%m%d) \
     --years  31,32,33,34,35,36,37,38,39,40,41,42,43,44 \
     --workers 4
   ```

### Key paths
- Corpus: `data/aim_source_prep_v1/` (375,732 rows, FY31–44)
- Truth sidecar: `data/aim_source_prep_v1/eva_source_truth.csv`
- Gate: `tracks/D-experiment/aim/AIM_V1_ADMISSION_GATE.md`
- Driver: `scripts/run_aim_measured_v1.sh`

---


## 2026-12-01 00:29:45 AZT (UTC−07:00) (TRACK D / AIM + DATA): Zenodo upload in progress

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01, session 5)

Launched upload of new eVA 2016–2027 procurement data and VA reference tables to Zenodo.

**What was done:**

1. Confirmed all prior Zenodo records (23846362, 24015791, 24021539, 24022681, 24022832,
   24023167) are published (`state=done submitted=True`).

2. Diagnosed that the existing `zenodo_upload.py` used the legacy deposit API (bucket URL);
   Zenodo now uses InvenioRDM — files must be uploaded via `/api/records/{id}/draft/files`.

3. Wrote `scripts/upload_eva_reference_zenodo.py` — creates one new draft record and uploads
   18 files (12 eVA procurement CSVs 2016–2027 + eva_data_dictionary.csv + 5 VA reference
   tables). Uses InvenioRDM files API (register → PUT content → commit). Resumes safely.
   Fixed dry-run not to persist progress.

4. Created draft record **24709912** on Zenodo.

5. Upload running in background (PID 7035) — currently on `eva_procurement_2016.csv`
   (1017 MB). With 11.4 GB total expect 15–30+ minutes.

### What to do next session (or when upload completes)

```
# 1. Verify upload completed:
kill -0 7035 2>/dev/null && echo RUNNING || echo EXITED
cat /tmp/zenodo_eva_upload.log

# 2. Check progress file has all 18 files:
python3 -c "import json; p=json.load(open('zenodo_eva_ref_progress.json')); print(len(p.get('uploaded',[])), 'uploaded')"

# 3. Confirm Zenodo draft has 18 files:
curl -s -H "Authorization: Bearer $ZENODO_TOKEN" \
  "https://zenodo.org/api/records/24709912/draft/files" \
  | python3 -c "import json,sys; r=json.load(sys.stdin); entries=r.get('entries',[]); print(len(entries), 'files on Zenodo')"

# 4. If upload was interrupted, resume:
python3 scripts/upload_eva_reference_zenodo.py

# 5. When all 18 files are confirmed, review and publish:
#    https://zenodo.org/uploads/24709912
#    Then update TODO.md (tick off the Zenodo item) and STATUS.md.
```

### Key paths

- Script: `scripts/upload_eva_reference_zenodo.py`
- Progress: `zenodo_eva_ref_progress.json`
- Draft: `https://zenodo.org/uploads/24709912`

---


## 2026-12-01 00:28:05 AZT (UTC−07:00) (TRACK D / AIM): EvaSourcePrep — amendment signal corrected, corpus final

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01, session 4)

Investigated why FRICTION dominated 99.1% of vendors; found and corrected two bugs.

**Bugs fixed:**

1. **Quoted-header 2024 file** (fix 1, prior entry): `normalizeHeader` strips quotes — already done.

2. **Wrong amendment signal:** `Line_Total_Change != 0` was used as the amendment flag.
   That field is a continuous financial delta (original order total minus final amount) —
   it is non-zero on virtually every PO line because prices and quantities change. The
   correct amendment indicator is `Order #` carrying a `-V\d+` version suffix
   (e.g. `A204_Z0007707-V3`). 18.4% of rows in the 2023 sample carry this suffix;
   the original check fired on ~100% of rows.

**Changes:**
- [`EvaSourcePrep.scala`](../../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/EvaSourcePrep.scala):
  replaced `line_total_change` required column and `abs(change) > 0` logic with
  `order_#` column and `AmendmentSuffix` regex (`-V\d+$`). Also added field-level
  quote stripping on evaId, ordered, received, and orderNo values.
- [`EvaSourcePrepSpec.scala`](../../02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/corpus/EvaSourcePrepSpec.scala):
  all three inline-CSV tests updated to use minimal 7-column headers and `-V` suffix rows.
- [`EVA_SOURCE_PREP_GATE.md`](../../tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md):
  amendment definition corrected; observed distribution recorded.

**213 Scala tests pass.**

**Final corpus (`data/aim_source_prep_v1/`):**

| Archetype | Count | % assigned |
|---|---|---|
| NO_INFORMATION_LOSS | 17,975 | 67.0% |
| SEASONALITY | 5,587 | 20.8% |
| FRICTION | 2,646 | 9.9% |
| COMMITMENT_MISLEADS | 629 | 2.3% |
| STRESS | 1 | <0.1% |
| INSUFFICIENT_DATA | 1,908 | (excluded) |

Corpus is diverse and suitable for the commitment-vs-posted information-loss study.

### What to do next session

The corpus source files (`eva_prep_sources/VA_opendata_AIM_FY{YYYY}.txt`) are ready
to feed into the existing measured-run pipeline. Next step is writing the AIM engine
admission gate for that run — analogous to the existing Phase 2 measured-run gate.

That gate needs to declare:
- workload identity (AIM-v1)
- input source: `data/aim_source_prep_v1/eva_prep_sources/`
- truth sidecar: `data/aim_source_prep_v1/eva_source_truth.csv`
- which fiscal years to run (FY2018–FY2022, matching available files)
- controls: per-year reconciliation + archetype-retention check (verify truth labels
  survive through to the reporting output)

Owner decision needed: which fiscal year(s) to run first (single-year pilot vs. all 5).

---


## 2026-12-01 00:19:52 AZT (UTC−07:00) (TRACK D / AIM): EvaSourcePrep — full-corpus run complete

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01, session 3)

Ran `EvaSourcePrep.prepare` against the full 12-year eVA procurement corpus.

**Completed:**

1. **Bug fixed — quoted-header 2024 file:** `eva_procurement_2024.csv` reverted to the
   pre-2023 quoted-column style (`"Entity Code"` with surrounding quotes). After splitting
   on `,`, tokens arrived as `"entity_code"` (with quotes), not `entity_code`, so the
   required-column check failed and the file was silently skipped. Fixed `normalizeHeader`
   to strip surrounding double-quotes before collapsing spaces. Added one new test.
   213 Scala tests pass (212 prior + 1 new).

2. **Full-corpus run:** All 12 eVA files processed (170s).
   Output: `data/aim_source_prep_v1/`
   - `PREP_COMPLETE`: `vendors=28722 excluded=24 source_rows=28924`
   - `eva_source_truth.csv`: 28,746 rows (header + 28,745 vendor rows)
   - `eva_prep_sources/`: 5 fiscal-year files (FY2018–FY2022), 28,929 total rows
   - `prep_metrics.csv`: full archetype distribution

3. **All gate checks pass:**
   - No archetype labels in any `VA_opendata_AIM_FY*.txt` file
   - `eva_source_truth.csv` row count matches `prep_metrics.csv` total_vendors
   - Output in `data/aim_source_prep_v1/`, not in `data/external/eva/`

4. **Finding — archetype skew:** FRICTION 28,463 (99.1%), SEASONALITY 80, NO_LOSS 171,
   COMMITMENT_MISLEADS 8, STRESS 0. Nearly all multi-year eVA vendors have amendment
   rates ≥ 20% (FRICTION threshold). Archetype diversity is too low for a valid
   commitment-vs-posted information-loss study on this corpus as configured.

### What to do next session

```
Owner decision required (one of):

A. Threshold review: raise FRICTION amendment_rate threshold (e.g. 0.50 or 0.70)
   so only genuinely high-revision vendors are classified FRICTION, leaving more
   room for SEASONALITY, NO_LOSS and MISLEADS to emerge.

B. Re-balanced design: instead of assigning each real vendor to its natural
   archetype, build a stratified corpus that forces a desired distribution
   (e.g. 20% per archetype) by sampling vendors selectively per archetype.

C. Proceed with existing skewed corpus and treat it as a "FRICTION-dominant"
   real-world finding; note the limitation in the AIM evidence.

After owner decision, the next implementation step is one of:
  - Adjust thresholds in EvaSourcePrep.assignArchetype and re-run
  - Add a rebalance() pass to buildProfiles
  - Write the AIM engine admission gate for the existing output
```

### Key paths

- Fix: `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/EvaSourcePrep.scala` (normalizeHeader)
- New test: `02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/corpus/EvaSourcePrepSpec.scala`
- Corpus output: `data/aim_source_prep_v1/`
- Gate: `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md`

---


## 2026-12-01 00:07:40 AZT (UTC−07:00) (TRACK D / AIM): EvaSourcePrep — implemented and tested

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01, session 2)

Implemented `EvaSourcePrep` exactly as specified in the previous handoff and gate declaration.

**Completed:**

1. `EvaSourcePrep.scala` — corpus package, `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/`.
   - `normalizeHeader` — collapses spaces/underscores, lowercases, handles both pre-2023 and 2023+ eVA header styles.
   - `fiscalYear` / `fiscalQuarter` — Virginia fiscal year (Jul–Jun) from MM/DD/YYYY ordered date.
   - `parseDays` — lag days between ordered and received date; None when either is absent or received < ordered.
   - `headerIndex` — builds column-index map from raw header line.
   - `streamEvaFiles` — streams 12 eVA files sequentially, accumulates `VendorYearStats` per (evaId, fiscalYear); rows where evaId is blank or fiscal year cannot be parsed are skipped.
   - `buildProfiles` — groups per-vendor-year stats into `VendorProfile` with computed means and lag trend.
   - `lagTrend` — YoY average change in median lag; 0.0 if fewer than 2 years of median-lag data.
   - `assignArchetype` — priority: FRICTION > STRESS > SEASONALITY > MISLEADS > NO_LOSS; INSUFFICIENT if none fire.
   - `writeTruth` — writes `eva_source_truth.csv`; archetype labels appear only here, never in source files.
   - `writeSources` — emits tab-delimited PO rows in existing 19-column raw format; archetype signal embedded in `ORDEREDDATE` placement and `PONUMBER` revision suffix; no archetype label in output.
   - `prepare` — full pipeline with `.attempt` → atomic rename, writes `PREP_COMPLETE`, `prep_metrics.csv`.
   - `main` — takes `--evaDir` and `--out` args via `LedgerApp.parseArgs`.

2. `EvaSourcePrepSpec.scala` — 21 tests, all pass.
   - `normalizeHeader` handles spaces, underscores, mixed case, multiple consecutive separators.
   - `fiscalYear` / `fiscalQuarter` correct for all four quarter boundaries and unparseable dates.
   - `parseDays` handles missing, same-day, 365-day, and reversed-date cases.
   - `assignArchetype` fires each of the five archetypes on the correct threshold, plus INSUFFICIENT.
   - `streamEvaFiles` with space-header (pre-2023) and underscore-header (2023+) inline CSVs.
   - `writeTruth` / `writeSources` — archetype labels appear in truth file and absent from source files.
   - `prepare` integration — PREP_COMPLETE exists, metrics file has `total_vendors,`, no archetype label in source files, truth file not in eVA input dir, `.attempt` cleaned up.

3. 191 baseline tests unchanged; 212 total, all pass.

### Key paths

- Implementation: `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/EvaSourcePrep.scala`
- Spec: `02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/corpus/EvaSourcePrepSpec.scala`
- Gate: `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md`
- eVA source: `data/external/eva/eva_procurement_{2016..2027}.csv` (12 files, ~20.1M rows, ~11 GB)

### What to do next session

```
1. Run the full EvaSourcePrep against the real eVA corpus:
   cd 02-foundation/va_pipeline
   sbt "runMain org.universalledger.foundation.va.corpus.EvaSourcePrep \
     --evaDir ../../data/external/eva \
     --out ../../data/aim_source_prep_v1"

2. Inspect PREP_COMPLETE: verify vendor count and archetype distribution look plausible
   (expect 50K–200K distinct vendors across 12 years; archetype distribution should
   not be dominated by INSUFFICIENT_DATA; at least a few hundred SEASONALITY/FRICTION
   vendors expected).

3. Inspect eva_source_truth.csv (top 20 rows) and prep_metrics.csv.

4. Confirm no archetype labels appear in any VA_opendata_AIM_FY*.txt file:
   grep -l SEASONALITY data/aim_source_prep_v1/eva_prep_sources/ — expect no matches.

5. Gate step 7 (§8 of EVA_SOURCE_PREP_GATE.md): confirm output is NOT in an
   engine-scanned directory (data/external/eva is not scanned; data/aim_source_prep_v1 is new).

6. After inspection passes all gate steps, the eva_prep_sources/ files are ready
   to be fed into the existing measured-run pipeline as a new run input set.
   That is a separate session with its own admission gate.
```

### What NOT to do

- Do not modify `transStandardize.scala` or any existing engine class.
- Do not place `eva_source_truth.csv` in any engine-scanned directory.
- Do not load all 20M eVA rows into memory — EvaSourcePrep streams file by file.

---



## 2026-11-30 23:55:28 AZT (UTC−07:00) (TRACK D / AIM): EvaSourcePrep — gate complete, implementation ready

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Session summary (2026-12-01)

This session completed all preparatory work for the AI-substrate corpus generation.
No Scala was written yet. All decisions are resolved and gates are declared.

**Completed:**

1. Downloaded 5 VA reference tables from `github.com/KipTwitchell/universal_ledger/data`
   into `data/`: `aRefFundCSV.txt` (10,645 rows), `aRefObjectCSV.txt` (472),
   `aRefProgramCSV.txt` (2,486), `aRefSourceCSV.txt` (2,275), `aRefAgencyCSV.txt` (326).

2. Downloaded 12 years of eVA procurement data (2016–2027) from `data.virginia.gov`
   into `data/external/eva/`: **~20.1M PO line rows, ~11 GB**.
   Manifest: `data/external/README.md`.

3. Resolved all four owner decisions in `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`.
   All five archetypes, all owner questions answered.

4. **Corrected the generation design**: the right layer is source preparation
   (`EvaSourcePrep`, corpus package), not a test-scoped fixture. The eVA data
   provides real dimensional variety (247+ agencies, 158+ NIGP classes) that the
   current Phase 2 corpus (2 agencies, 2 funds, 2 commodities) cannot.

5. Gate declaration written: `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md`.

### What EvaSourcePrep does (next session implements this)

**Layer:** corpus package — same layer as `PhaseTwoCorpus`, `PhaseTwoWhollySources`.
**Location:** `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/EvaSourcePrep.scala`

**Algorithm:**
1. Stream all 12 `eva_procurement_{2016..2027}.csv` files sequentially.
   Headers differ: 2016–2022 use spaces (`Entity Code`), 2023+ use underscores
   (`Entity_Code`). Normalize by collapsing spaces/underscores to find columns
   by canonical name. The 44 columns are identical in content.
2. Per row, extract: `eVA ID` (col 37), `Entity Code` (col 1), `NIGP #` (col 3),
   `Ordered Date` (col 22), `Most Recent Receiving Date` (col 23),
   `Line Total Change` (col 12), `Line Total` (col 11).
3. Parse `Ordered Date` as MM/DD/YYYY. Virginia fiscal year starts July 1:
   fiscal Q1 = Jul–Sep, Q2 = Oct–Dec, Q3 = Jan–Mar, Q4 = Apr–Jun.
4. Per `eVA ID` per fiscal year, accumulate:
   - `q1Rows` — rows with `Ordered Date` in fiscal Q1
   - `totalRows` — all rows
   - `amendedRows` — rows where `|Line Total Change| > 0`
   - `lagDays` — `Most Recent Receiving Date` - `Ordered Date` where both present
5. After all files: compute per-vendor-year stats, then per-vendor trend
   (is `lagDays_median` increasing YoY?).
6. Assign archetype using thresholds in `EVA_SOURCE_PREP_GATE.md` §5.
7. Write `eva_source_truth.csv` (vendor → archetype). This file never enters engine.
8. Emit synthetic source records in the existing raw PO tab-delimited format —
   same 19-column schema as `VA_opendata_FY2003_small.txt` (quoted tab-delimited):
   `PONUMBER  AGENCY  ORDEREDDATE  VENDORCOMMODITYDESC  QUANTITYORDERED  PRICE
    VENDORID  VENDORNAME  VENDORADDRESS  VENDORCITY  VENDORSTATE  VENDORPOSTALCODE
    VENDORLOC_EMAILADDRESS  NIGPCODE  NIGPDESCRIPTION  UOMCode  UOMDesc
    VENDORPARTNUMBER  MANPARTNUMBER`
   The archetype signal is embedded by adjusting `ORDEREDDATE` per archetype
   (seasonality, lag drift) and by writing revision-suffix `PONUMBER`s for friction.

**Memory contract:** accumulate per-vendor-year summary only (not individual rows).
~50K–200K distinct vendor-years → well within standard JVM heap.

### Key paths

- eVA source: `data/external/eva/eva_procurement_{2016..2027}.csv`
- eVA data dictionary: `data/external/eva/eva_data_dictionary.csv`
- Reference tables: `data/aRef{Agency,Fund,Object,Program,Source}CSV.txt`
- Gate declaration: `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md`
- Requirements: `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md` (top section updated)
- Existing raw PO format: `data/VA_opendata_FY2003_small.txt` (19-col, tab-delim)
- Existing PO parser: `02-foundation/va_pipeline/src/main/scala/.../transStandardize.scala`
  (reads cols 0–18 by position after splitting on tab delimiter)
- Phase 2 corpus: `session-run.tmp/phase2_measured_v2_20261130/validation/report/relationships.csv`
  (5,000 vendors, 14 FY, only 2 agencies/funds/commodities — the limitation being addressed)

### Implementation plan for next session

```
1. sbt test  — confirm 191 baseline tests still pass before touching anything

2. Implement EvaSourcePrep.scala
   Location: 02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/
   Package:   org.universalledger.foundation.va.corpus
   Structure:
     object EvaSourcePrep {
       case class VendorYearStats(evaId, fiscalYear, q1Rows, totalRows,
                                  amendedRows, lagDaysList)
       case class VendorProfile(evaId, archetype, basis, annualStats)
       def normalizeHeader(raw: String): String  // spaces/underscores → canonical
       def fiscalYear(orderedDate: String): Int   // MM/DD/YYYY → fiscal year
       def fiscalQuarter(orderedDate: String): Int // 1=Jul-Sep,2=Oct-Dec,3=Jan-Mar,4=Apr-Jun
       def parseDays(ordered: String, received: String): Option[Int]
       def assignArchetype(profile: VendorProfile): String
       def streamEvaFiles(files: Seq[File]): Map[(String,Int), VendorYearStats]
       def writeTruth(profiles, out)
       def writeSources(profiles, out)  // emits tab-delimited PO rows per archetype signal
       def prepare(evaDir, out): Unit
       def main(args)
     }

3. Implement EvaSourcePrepSpec.scala
   Location: 02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/corpus/
   Tests:
     - normalizeHeader handles spaces and underscores
     - fiscalYear/fiscalQuarter correct for Jul/Sep/Jan/Jun boundary dates
     - parseDays handles missing dates, same-day, 365+ day gaps
     - assignArchetype: each archetype fires on correct threshold
     - streamEvaFiles: small inline CSV → correct VendorYearStats
     - writeTruth: no archetype labels appear in source output file
     - prepare: PREP_COMPLETE written, row counts match

4. sbt test  — all tests including new spec must pass

5. Update tracks/D-experiment/aim/STATUS.md and SESSION_HANDOFF.md
```

### What to NOT do

- Do not run the eVA files through the financial engine directly — EvaSourcePrep
  produces *source records* that the engine will process in a subsequent run.
- Do not modify `transStandardize.scala` or any existing engine class.
- Do not add the truth file to any engine-scanned input directory.
- Do not load all 20M eVA rows into memory — stream file by file.

---

## 2026-11-30 23:51:00 AZT (UTC−07:00) (TRACK D / AIM): Generation design corrected — EvaSourcePrep replaces small fixture

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Design correction this session

The initial design proposed a small test-scoped generation fixture (50–200 vendors)
reading reference tables. This is the wrong layer. The right design is a **source
preparation job** in the corpus package, reading the real eVA procurement data
(20M PO rows, 2016–2027) and emitting source records the existing financial engine
processes unchanged.

**Why:** The Phase 2 corpus has only 2 agencies, 2 funds, 2 commodities. A small
synthetic slice from reference tables adds no information-loss signal the QILM
pilot hasn't already explored. The eVA data provides 247+ agencies, 158+ NIGP
classes, real ordering seasonality, real amendment rates, and real
commitment-to-payment lag — the dimensional variety the experiment requires.

**What was discarded:**
- `AiSubstrateFixture.scala` (test-scoped, wrong layer) — deleted
- `AI_SUBSTRATE_FIXTURE_GATE.md` — deleted

**What replaces it:**
- `EvaSourcePrep` (corpus package, source preparation layer, same as `PhaseTwoCorpus`)
- Gate declaration: `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md`
- Design recorded in `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md` (top section)

### What EvaSourcePrep does

1. Reads `data/external/eva/eva_procurement_{2016..2027}.csv`
2. Per vendor per year: derives ordering seasonality (quarter of `Ordered Date`),
   amendment rate (`Line Total Change != 0` rows), and lag (`Ordered Date` →
   `Most Recent Receiving Date` gap)
3. Assigns each vendor to one of the five archetypes (deterministic, frozen seed)
4. Writes `eva_source_truth.csv` — truth file, never enters the engine
5. Emits synthetic source records in the existing raw eVA PO tab-delimited format

The existing TTL → ARE → CKB engine processes those records unchanged.
Output: `relationships.csv` with full real dimensional variety.

### Next steps

- Gate declaration: `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md` (in progress)
- `EvaSourcePrep.scala` in `02-foundation/va_pipeline/src/main/scala/.../corpus/`
- `EvaSourcePrepSpec.scala`
- sbt test — existing 191 tests must still pass

---

## 2026-11-30 23:34:51 AZT (UTC−07:00) (TRACK D / AIM): eVA procurement data downloaded; all four original owner decisions resolved

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### What completed this session

Downloaded all 12 available years of eVA procurement data (2016–2027) from
`data.virginia.gov` into `data/external/eva/`:

| Years | Total rows | Total size |
|---|---|---|
| 2016–2027 (12 files) | ~20.1 million PO line rows | ~10 GB |

Also downloaded VA FTE employment data into `data/external/dpb/va_fte_employment.xlsx`.

**All four original owner decisions from `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`
are now resolved:**

1. ✓ **External data sources** — eVA 2016–2027 downloaded. DGS COVITS not
   programmatically accessible; `Contract Type` field in eVA data covers the
   statewide-vs-one-off distinction. DPB appropriations not available as bulk
   CSV; `BudgetRules.csv` covers the signal.
2. **Truth file format** — still open (owner decision required).
3. **Abstention scoring** — still open (owner decision required).
4. ✓ **Dimensional scaffolding scope** — five `aRef*` tables + `VendorMaster_real_sample.csv`
   calibrated by eVA frequency distributions.

### Key signals confirmed in eVA data

- **Ordering seasonality:** Strong July–August ordering surge (new VA fiscal
  year starts July 1) is directly observable in `Ordered Date`. Real signal
  for the `SEASONALITY_PRESERVED_IN_COMMITMENT` archetype.
- **Amendment signal:** `Line Total Change != 0` rows = PO was revised.
  Real signal for `FRICTION_VISIBLE_IN_COMMITMENT`.
- **Commitment-to-payment lag:** `Ordered Date` → `Most Recent Receiving Date`
  gap per vendor per year. Real signal for `STRESS_SIGNAL_IN_COMMITMENT_LAG`.
- **Contract type taxonomy:** `2-Mandatory Statewide`, `5-Optional Statewide`,
  `51-Agency Optional`, `50-Agency Mandatory`, `60-Cooperative`, plus
  `1-Mandatory Source` and `8-Purchasing Agreement`.
- **247+ distinct agencies** in a single year; 158+ distinct NIGP 3-digit
  commodity classes.

### Remaining open decisions before Scala

Owner decisions 2–3 in `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`:

2. **Truth file format** — all five archetype labels, or just the three
   information-loss cases (`SEASONALITY`, `FRICTION`, `LAG_DRIFT`) plus the
   control (`NO_INFORMATION_LOSS`) for the first run?
3. **Abstention scoring** — is `COMMITMENT_MISLEADS` in scope for the first
   evaluation pass?

### Key paths

- eVA data: `data/external/eva/eva_procurement_{2016..2027}.csv`
- Data dictionary: `data/external/eva/eva_data_dictionary.csv`
- DPB employment: `data/external/dpb/va_fte_employment.xlsx`
- External manifest: `data/external/README.md`
- Updated requirements: `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`

---

## 2026-11-30 23:22:18 AZT (UTC−07:00) (TRACK D / AIM): VA reference files downloaded; dimensional scaffolding scope resolved

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### What completed this session

Fetched all five `aRef*` reference tables from
`github.com/KipTwitchell/universal_ledger/data` and placed them in `data/`:

| File | Rows | Cols | Status |
|---|---|---|---|
| `data/aRefAgencyCSV.txt` | 326 | 3 | already populated — verified unchanged |
| `data/aRefFundCSV.txt` | 10,645 | 5 | was empty locally — now populated |
| `data/aRefObjectCSV.txt` | 472 | 5 | was empty locally — now populated |
| `data/aRefProgramCSV.txt` | 2,486 | 8 | new addition |
| `data/aRefSourceCSV.txt` | 2,275 | 6 | new addition |

All row and column counts verified against GitHub source after download.

**Owner decision #4 from `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`
(dimensional scaffolding scope) is now resolved.** The dimensional pool for the
first AI-substrate generation slice is: five `aRef*` tables + `VendorMaster_real_sample.csv`.

An object-class-to-archetype mapping was recorded in the requirements doc:
object class 12 (Contractual Services) → `FRICTION_VISIBLE_IN_COMMITMENT`;
class 13 (Supplies) → `SEASONALITY_PRESERVED_IN_COMMITMENT`;
class 14/21 (Transfer Payments, Property Improvements) → `STRESS_SIGNAL_IN_COMMITMENT_LAG`;
class 15 (Continuous Charges) → `NO_INFORMATION_LOSS` control case;
class 22 (Equipment) → `FRICTION_VISIBLE_IN_COMMITMENT`.

### Remaining open decisions before Scala

Owner decisions 1–3 in `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md` remain open:

1. **Which additional VA open data sources** (eVA contract awards, DGS COVITS) to
   pull for the commitment-to-payment lag three-layer structure — or proceed with
   the five `aRef*` tables alone for the first slice.
2. **Truth file archetype labels** — all five, or just the three testable
   information-loss cases (`SEASONALITY`, `FRICTION`, `LAG_DRIFT`) plus the
   control (`NO_INFORMATION_LOSS`) for the first run.
3. **Abstention scoring** — is `COMMITMENT_MISLEADS` in scope for the first
   evaluation pass?

### Key paths

- Downloaded reference data: `data/aRef{Agency,Fund,Object,Program,Source}CSV.txt`
- Updated requirements: `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`

---

## 2026-11-30 21:37:01 UTC (14:37 AZT, UTC−07:00) (TRACK D / AIM): AI-substrate design revised — real VA open data as dimensional scaffolding

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### Design revision established this session

This session read the full monograph
(`/Users/ktwitchell001/Library/CloudStorage/OneDrive-Personal/Documents/Monograph/
Architecture-of-Economic-State-Monograph-Full-2026-11-29.md`) and identified a
deeper framing problem in the AI-substrate generation design proposed in the
previous handoff (2026-11-30 14:44 AZT). The revision below supersedes the
dimensional design table in that entry. The generation contract and what does NOT
need regeneration are unchanged.

### The reframing: information loss, not relationship navigation

The previous handoff framed the AI-substrate slice as a "structural relationship
navigation" problem — can the model find connections between vendors across varied
agencies? The monograph (Paper 2 §5.1, §5.3) frames the actual experiment more
precisely: **does information destroyed by the posting step carry predictive signal
that the pre-posting commitment layer preserves?**

This is a different question. It requires the synthetic corpus to be organized
around *what the posting step destroys*, not around *what dimensional structure the
model must navigate*. The three things the posting step destroys that are testable:

1. **Commodity timing** — when an agency ordered vs. when it paid. A vendor with
   seasonal ordering patterns that flatten to uniform payments in the expenditure
   ledger is the basic information-loss case. The commitment layer preserves the
   ordering seasonality; the posted layer does not.

2. **Revision rate** — how many times a PO was amended before payment. High
   amendment rates signal procurement friction. The expenditure record carries only
   the final payment; the commitment layer carries the full amendment history.

3. **Commitment-to-payment lag** — the interval between commitment and expenditure.
   This is the pre-default signal analog from the monograph (§1 intro): a vendor
   whose lag increases over time shows a stress pattern invisible in the expenditure
   ledger.

**The truth file for the AI-substrate slice is not primarily about which vendors are
connected to which agencies.** It is about: for each vendor, what commitment-layer
signal was destroyed by posting, and is that signal predictive of something
observable in the expenditure layer? That is what the experiment tests.

### Revised design: real VA open data as dimensional scaffolding

The key insight from this session: use real VA dimensional data with
**owner-assigned associations** rather than fully synthetic dimensions.

**Why this works:**

The model cannot recover the real VA relationships because you are not using
those — you are assigning the associations yourself. But the dimensional scaffolding
(agency spending volumes, commodity frequency distributions, fund type patterns,
contract cycle lengths) comes from real data you did not design. When the model
recovers your planted associations despite real noise you did not control, the
result is stronger than a fully synthetic test.

**The experimental discipline this requires:**

- Ground truth (which associations you planted) goes in the truth file only.
  The model never sees the truth file.
- Real VA dimensional data populates the visible records.
- The planted signal (commitment-layer information) is present in the commitment
  layer and absent from the posted layer by construction.
- Running the same test twice — once on posted substrate, once on commitment
  layer — measures what the posting step destroyed.

### VA open data sources that provide honest variability

These are publicly available VA sources that provide real dimensional scaffolding
the generation cannot fabricate:

| Source | What it provides | Why it adds honest variability |
|---|---|---|
| **eVA purchase orders** (already in corpus) | Vendor-commodity concentration patterns, ordering seasonality, amendment rates | The existing corpus — real NIGP class distributions and ordering timing |
| **eVA contract awards** (`eva.virginia.gov/pages/eva-data-download.htm`) | Contract award → PO → expenditure three-layer structure; vendor performance ratings; delivery confirmations | Adds commitment-to-payment lag (real); adds commitment layer *above* PO (contract award precedes individual PO lines) |
| **DGS COVITS statewide term contracts** (`dgs.virginia.gov/procurement-services/state-contracts/`) | Which vendors have statewide contracts vs. one-off purchases; contract expiration/renewal events with effective dates | Structurally different vendor relationship patterns; temporal signal (contract renewal) invisible in expenditure ledger |
| **DPB appropriations** (`dpb.virginia.gov/budget/`) | Budget by agency/program/object as actual codes (not names); appropriations-to-expenditure gaps per agency | "Did an agency underspend or overspend in a commodity category" is observable; the gap is a real signal the generation cannot invent |
| **NIGP commodity hierarchy** (open portions from state procurement portals) | Full 2-digit class → 3-digit group → 5-digit item hierarchy | Richer commodity clustering; classes that naturally co-occur within agencies vs. those that don't |
| **VA Performs / VPAS** (`virginiaperforms.virginia.gov`) | Agency performance metrics linked to program outcomes | If a vendor's commodity connects to a measured outcome, that is real variation you didn't put there |

**The honest constraint on all of these:** none has a reliable cross-system vendor
key — the posting step was designed to discard instrument identity, and that design
decision is visible in every VA system's architecture. Use these sources as
*dimensional reference data*, not as source data for the financial engine.

### Revised vendor archetype design

Replace the previous dimensional design table (agencies 1–4 per vendor, etc.) with
archetypes organized by **commitment-layer signal strength**:

| Archetype | Commitment layer signal | Posted layer signal | Truth label |
|---|---|---|---|
| **Strong seasonal** | Ordering clusters Q1 of each year | Payments uniform across year | `SEASONALITY_PRESERVED_IN_COMMITMENT` |
| **High amendment rate** | 3–5 PO amendments before payment | Single expenditure record | `FRICTION_VISIBLE_IN_COMMITMENT` |
| **Lag drift** | Commitment-to-payment lag increases year-over-year | Expenditure amounts stable | `STRESS_SIGNAL_IN_COMMITMENT_LAG` |
| **Null signal (control)** | Commitment and payment layers carry identical timing | Expenditure reproduces commitment | `NO_INFORMATION_LOSS` |
| **Misleading commitment** | Commitment layer shows seasonal pattern; payments are unrelated | Payments follow a different seasonal pattern | `COMMITMENT_MISLEADS` |

Dimensional scaffolding (which agencies, which NIGP classes, which funds) is drawn
from real VA open data. The assignment of which vendor gets which archetype is the
owner's planted ground truth.

### What still requires owner decision before writing any Scala

1. **Which VA open data sources to pull first.** The eVA contract awards and DGS
   COVITS are the highest-value additions. Owner confirms which to access first.

2. **Truth file format.** The archetype labels above are proposed. Owner confirms
   whether these label types cover the first training run or whether a simpler
   subset is sufficient.

3. **How "correctly abstaining" is scored.** The `COMMITMENT_MISLEADS` archetype
   requires the model to abstain or flag uncertainty. Owner confirms how abstention
   performance is measured before the evaluation design is finalized.

4. **Dimensional scaffolding scope.** Owner confirms: use the existing aRef* reference
   tables plus eVA NIGP classes as the dimensional pool, or pull additional sources
   before generation begins.

### Key references

- Monograph (full read this session):
  `/Users/ktwitchell001/Library/CloudStorage/OneDrive-Personal/Documents/Monograph/
  Architecture-of-Economic-State-Monograph-Full-2026-11-29.md`
- Previous design entry: 2026-11-30 14:44 AZT in this file (generation contract and
  what does NOT need regeneration are unchanged)
- AIM corpus requirements: `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`
- Generation proposal: `docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md`
- VA open data artifacts (already in corpus):
  `data/aRefAgencyCSV.txt`, `data/aRefObjectCSV.txt`, `data/aRefFundCSV.txt`,
  `data/VendorMaster_real_sample.csv`

---

## 2026-11-30 14:44 AZT (UTC−07:00) (TRACK D / AIM): Corpus redesign required for relationship exploration

**Author:** Bob (agent session). Read STATUS.md and tracks/D-experiment/aim/STATUS.md first.

### The problem identified this session

The 8 continuation conversations exposed a data design problem, not a format
problem. The Phase 2 synthetic corpus has 2 agencies, 2 funds, 2 commodities,
1 contract type, and 2 event types — the same dimensional structure for every
vendor. The only variation across 5000 vendors is amounts and row counts over 14
years. That is a time-series corpus, not a relationship corpus.

The conversations reduce to: *here is a time series, what do you notice?* That is
a SQL query. It is not the QILM proposition, which requires a model to navigate
*structural relationships* — connections between entities, event types, dimensions
and agencies that vary per vendor and are non-obvious. The existing corpus was
designed to prove the financial engine at scale. It was not designed to have an
interesting relationship graph. Those are different objectives.

The AIM corpus requirements document (`docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`)
already specified what is needed: connected components spanning multiple process
records, historically disconnected sources with partial crosswalks, varied
agency/fund/commodity assignments per vendor, tentative outputs with later
completions, misleading overlaps and partial observations. None of that is in
the current corpus.

### What corpus regeneration requires

The goal is not to regenerate the financial engine corpus — the Phase 2 measured
run v2 is accepted and stays. The goal is a **separate AI-substrate corpus** whose
dimensional variety makes structural relationship navigation meaningful.

**Minimum requirements for a relationship-navigable corpus:**

1. **Dimensional variety per vendor.** Each vendor should appear in a varied
   but plausible set of agencies, funds, and commodity codes — not a fixed pair.
   A vendor that appears in 3 agencies across different years, shifts commodity
   codes, and has both PO commitments and direct payments creates genuine
   structural choices. The question "which agency relationship matters most for
   this vendor's payment pattern?" is only interesting if the answer varies.

2. **Event-type lifecycle links.** COMMITMENT and EXPENSE_PAYMENT need to be
   connected within the same vendor-year at the event level, not just as two
   independent annual totals at the same grain. A commitment that is later
   partially paid, fully paid, or cancelled tells a different structural story
   than a commitment that happens to coexist with payments in the same year.

3. **At least one connected-component pattern.** Two vendors that share an
   agency-commodity profile and show correlated activity — but are not explicitly
   linked in the data — give the model something to discover. The existing data
   has no such pattern because all vendors use the same two paths.

4. **At least one disconnected-source pattern.** A vendor that appears under two
   different agency codes in different years, with no explicit crosswalk, creates
   the "which records can reasonably be connected?" question the AIM requirements
   specify. The existing data cannot produce this because there is only one agency
   code per event type.

5. **At least one abstention-worthy overlap.** Two vendors with similar amounts
   and agency+commodity profiles, where the model should *not* claim a connection
   despite superficial similarity. This is the negative case; the existing corpus
   has no mechanism to generate it.

**What does NOT need to be regenerated:**

- The financial engine corpus (Phase 2 measured run v2) — stays, accepted.
- The QILM batch selector fixture (phase2_qilm_fixture_v1) — stays as mechanism
  evidence for one narrow sub-problem.
- The Phase 2 continuation conversations v1 — stays as format-design evidence
  and time-series anomaly examples (a valid sub-task, just not the full task).

### Proposed approach: a small AI-substrate generation slice

**Do not rebuild the 5000-vendor financial corpus.** Build a small separate
generation slice — 50–200 vendors, 3–5 fiscal years — whose sole purpose is
dimensional variety and structural relationship patterns for the AI substrate.
This does not go through the full financial engine pipeline. It is a Scala
generation job that produces a relationships-format CSV with varied dimensional
assignments, plus a truth file recording the intended structural patterns.

**Dimensional design for the slice:**

| Variable | Current corpus | AI-substrate slice |
|---|---|---|
| Agencies per vendor | 1 (fixed by event type) | 1–4, varies by year |
| Funds per vendor | 1 (fixed by event type) | 1–3, varies by commodity |
| Commodity codes | 2 (fixed) | 5–15 per vendor, drawn from a declared pool |
| Event-type linkage | Independent totals | Commitment→payment chains with partial/full/cancelled states |
| Connected components | None | 2–3 vendor clusters with shared agency-commodity profiles |
| Disconnected sources | None | 1–2 vendors split across two agency codes, no explicit crosswalk |
| Misleading overlaps | None | 1–2 vendor pairs with similar profiles but independent activity |

**Generation contract:**

- Scala job, test-scoped, like `QilmPhase2Fixture` — not part of the financial engine
- Outputs: `ai_substrate_relationships.csv` (same schema as the Phase 2 report),
  `ai_substrate_truth.csv` (vendor_id, structural_pattern, intended_connection)
- Frozen seed, deterministic, versioned
- 191 existing Scala tests must still pass after adding the generation job
- No new posting, CKB, or financial engine work

**Before writing any Scala:** owner confirms the dimensional design above is
the right direction. The truth file format needs owner input — specifically what
"structural pattern" labels are needed for the eventual training task.

### Key references

- AIM corpus requirements: `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`
- Generation proposal: `docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md`
- Current report schema: `session-run.tmp/phase2_measured_v2_20261130/validation/report/relationships.csv`
- Continuation conversations (time-series sub-task): `data/q2-development/continuation_conversations_v1/`

---


---

## Block 4: STATUS.md lines 62-66 (Populations A and B+C implementation notes, 2026-12-01), moved verbatim

2. **Population A — `SyntheticPayrollPrep.scala`**.
   Streams real APA expenditure CSVs, identifies payroll batch rows by VENDOR_NAME prefix, groups by AGENCY×OBJ_2DIGIT×MONTH, decomposes each batch total into N synthetic employee records with deterministic `PE`-prefixed IDs (via `StablePartyIdentity.opaque`). Control: sum(employee amounts per batch key) = real batch total (tolerance 0.01). Writes `VA_APA_EXP_SYNTHETIC_FY{YYYY}.csv` and `employee_truth.csv` sidecar. Step `spp` registered.

3. **Populations B+C — `SyntheticRevenuePrep.scala`**.
   Streams real APA revenue CSVs, filters to 6 high-signal instruments (employer withholding, estimated income, motor vehicle, deeds of conveyance, recording deeds, deeds of trust), decomposes monthly aggregates into synthetic remitters with `RS`-prefixed IDs. Control: sum(remitter amounts per SOURCE×MONTH) = real aggregate. Writes `VA_APA_REV_SYNTHETIC_FY{YYYY}.csv` and `remitter_truth.csv` sidecar. Step `srp` registered.
