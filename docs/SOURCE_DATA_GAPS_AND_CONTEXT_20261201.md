# Source Data Gaps and Context — 2026-12-01

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

**Author:** Bob (agent session, 2026-12-01 session 7)
**Purpose:** Record gaps in source data usage identified during the AIM-v1 work.
These gaps have been present for weeks and affect how broadly the AI training
substrate can be built. Read this before beginning any new AI or reporting work.

---

## The Central Gap: We Are Not Using the Full Corpus as the AI Substrate

The Virginia corpus — 224 million SJE rows, 14 years (FY2003–FY2016), 98,865
real vendors — is **the primary financial substrate for the three-model experiment
(Paper 2)**. It is verified, balanced, Gold-archived, and sitting on disk.

The AIM work done on 2026-12-01 ran a **751K-row PO-only fixture** (26,838 vendors,
one synthetic row each per year) as a signal-verification gate. That fixture is
entirely disconnected from the full corpus. It cannot serve as AI training data.

**The three-model experiment has never been run.** No model has been trained on
any of the corpus outputs. The status in `docs/CURRENT_RESULTS.md` says `not run`.

---

## Gap 1: Fund, Object, Program, Source Reference Tables Are Empty

The pipeline has five reference tables that resolve dimension codes to human-readable
names. These are side-loaded during the TTL step (step `2`/`ttl`) and enrich every
SJE with agency names, fund names, object descriptions, etc.

**Current state:**
```
/Users/ktwitchell001/workspace/va_fresh_root/aRefAgencyCSV.txt  — 327 rows  (populated)
/Users/ktwitchell001/workspace/va_fresh_root/aRefFundCSV.txt    — 0 rows    (EMPTY)
/Users/ktwitchell001/workspace/va_fresh_root/aRefObjectCSV.txt  — 0 rows    (EMPTY)
/Users/ktwitchell001/workspace/va_fresh_root/aRefProgramCSV.txt — 0 rows    (EMPTY)
/Users/ktwitchell001/workspace/va_fresh_root/aRefSourceCSV.txt  — 0 rows    (EMPTY)
```

**Impact:** Every pipeline run to date has produced SJEs with unresolved fund,
object, program, and source codes. The pipeline warns about this but continues.
The report output — `movement_history.csv`, `balance_history.csv`, the aggregate
graph — contains numeric codes (`0000`, `06000`) where names should be. This
degrades every AI view that uses fund or object as a dimension.

**What the new Zenodo upload contains:** The 18 files in Zenodo record 24709912
(currently uploading) include `aRefAgencyCSV.txt`, `aRefFundCSV.txt`,
`aRefObjectCSV.txt`, `aRefProgramCSV.txt`, `aRefSourceCSV.txt` — the full VA
reference tables. These need to land in `data/` once the upload completes and
the download script is updated.

**Action needed:** Populate the reference tables from the Zenodo record once
published, then rerun at minimum the reporting step against the full corpus
to get enriched dimension names into the AI views.

---

## Gap 2: eVA Vendor IDs Do Not Match VA Corpus Vendor IDs

The eVA procurement system uses its own entity codes:
```
C1000, C10021, 2-Mandatory Statewide Contract, ...
```

The VA expenditure/PO data (the full corpus) uses 9-digit Virginia vendor numbers:
```
004321519, 177118411, 086711962, ...
```

These are **different identifier systems**. The `eva_source_truth.csv` produced
by `EvaSourcePrep` (26,838 vendors with behavioral archetypes: SEASONALITY,
FRICTION, NO_LOSS, MISLEADS) cannot be directly joined against the full corpus
SJEs. The archetype labels derived from 12 years of real eVA purchasing behavior
are currently inaccessible to any analysis of the 100M-record Virginia corpus.

**What is needed:** A crosswalk table from eVA entity codes to Virginia vendor
numbers. The eVA data contains both the `Entity Code` (eVA ID) and vendor name /
tax ID fields that may resolve to the Virginia vendor number. This crosswalk
does not currently exist in the repository.

**Value if resolved:** 26,838 vendors with real behavioral archetypes (derived
from actual Q1 concentration, amendment rates, lag trends) become enrichment
features across the full 98,865-vendor Virginia corpus — usable as a training
signal dimension for the three-model experiment.

---

## Gap 3: The Three-Model Experiment Has Never Been Run

This is the central empirical claim of Paper 2. It compares:

1. **Model 1 (Balance-derived):** trained on posted GL features only
2. **Model 2 (IL-FineTune):** trained on the Instrument Ledger (vendor-keyed,
   pre-aggregation, with event sequence)
3. **Model 3 (Pre-hierarchy native):** trained on the raw pre-posting SJE stream
   (commitment dates, PO numbers, the full sequence before the GL discards it)

**Current state:** Python preparation scripts exist on the merged `aim-three-model`
branch. The plan is in `docs/THREE_MODEL_EXPERIMENT_PLAN.md`. No model has been
trained. No comparison has been run. The core hypothesis of the monograph —
that the event stream contains information the GL cannot recover — has not been
empirically tested against the full corpus.

**Blockers to resolve before running:**
- Reference tables (Gap 1) — enriched dimensions make Model comparisons richer
- Decision D9: Net Income ground truth (what is the prediction target?)
- Python approval: each training/scoring script needs explicit owner approval
  per AGENTS.md before writing

---

## Gap 4: AIM-v1 Run Is a Signal Gate, Not a Training Corpus

The AIM-v1 run completed 2026-12-01 (`session-run.tmp/aim_v1_run_20261201/`):
- 26,838 eVA vendors × 14 synthetic years = 751K SJEs
- PO-only (no expenditure records)
- Synthetic vendor IDs disconnected from the real VA corpus
- Purpose: verify archetype signal encoding survives the pipeline ✓

**This is not training data.** It is a verification fixture. Its outputs have
no path into either the Phase 2 fictional corpus or the real Virginia corpus.

---

## Gap 5: Phase 2 Fictional Corpus Has Only 2 Agencies/Funds

The Phase 2 measured run (`phase2_measured_v2_20261130`) generated a fictional
corpus with minimal dimensional variety:
- 2 agencies, 2 funds, limited commodity variety
- 5,001 synthetic vendors across FY2031–FY2044

This is noted in TODO.md under "AI-substrate corpus slice." The report output
(`movement_history.csv`, 1.98M rows) is the basis for the 8 development
continuation conversations, but the dimensional poverty means the AI cannot
learn fund-level or object-level patterns from it.

---

## What Should Happen Next (Priority Order)

### 1. Complete the Zenodo reference table upload and populate `data/`
The eVA reference files (Fund, Object, Program, Source tables) are uploading.
Once published, download them into `data/` and rerun reporting on the full
Virginia corpus to get enriched dimension names. This is the highest-leverage
single change — it makes every existing corpus output richer.

### 2. Build the eVA→VA vendor ID crosswalk
The eVA `Entity Code` field may resolve to Virginia vendor numbers via name
matching or tax ID. This is a bounded investigation against the existing data
files. It would unlock the 26,838 behavioral archetypes as enrichment features
across the full 100M-record corpus.

### 3. Run the three-model experiment on the full corpus
With the full 224M-row Virginia SJE corpus, the Gold report output, and the
reference-enriched dimension names, the three-model experiment has everything
it needs. The prediction tasks (vendor churn, spending patterns, event sequence
prediction) can be run against Models 1/2/3 to generate the core Paper 2 result.

### 4. Expand the Phase 2 corpus dimensionally
The fictional Phase 2 corpus needs more agencies, funds, and commodity variety
before it is a useful AI training substrate. The generation parameters are in
`PhaseTwoCorpus.scala` and `PhaseTwoCalibration.scala`.

---

## Key Paths

| Resource | Path | Status |
|---|---|---|
| Full Virginia corpus SJEs | Gold-archived, `va_fresh_root/` outputs | Verified, 224M rows |
| Reference tables (Agency) | `va_fresh_root/aRefAgencyCSV.txt` | 327 rows, populated |
| Reference tables (Fund/Object/Program/Source) | `va_fresh_root/aRef{Fund,Object,Program,Source}CSV.txt` | **EMPTY** |
| New reference tables | Zenodo record 24709912 (uploading) | Pending publication |
| eVA behavioral archetypes | `data/aim_source_prep_v1/eva_source_truth.csv` | 26,838 vendors |
| eVA→VA vendor crosswalk | Does not exist | **Missing** |
| Phase 2 report output | `session-run.tmp/phase2_measured_v2_20261130/validation/report/` | 1.98M rows |
| Three-model experiment | `docs/THREE_MODEL_EXPERIMENT_PLAN.md` | **Not run** |
| AIM-v1 run | `session-run.tmp/aim_v1_run_20261201/` | Signal gate only, not training data |
