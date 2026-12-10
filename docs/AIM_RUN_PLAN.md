# AIM Run Plan: Loss and Prior tests on the v3 corpus


> **PARKED 2026-12-10 — AIM1–5 closed by owner decision; this plan is not being implemented.** Kept as a record, not
> deleted. Its scale, disk and timing figures describe an abandoned pure-synthetic corpus and are stale: the test
> corpus is real Virginia (about 224M SJE records) supplemented by synthetic data. The "APPROVED" status below is
> the status when written and does not authorise work now. **CLOSED to AIM development sessions** (it names planted
> structure); see the AIM Blindness Rule in [`AGENTS.md`](../AGENTS.md).



**Written:** 2026-12-10 02:53 AZT (UTC−07:00), clock read at writing. **Author:** Bob (agent session).
**Status:** APPROVED by owner 2026-12-10 as the plan to implement (thresholds and the 8-hour Prior cap are the *proposed* values; owner may change them before the first full run). Nothing here has been run.
**Depends on:** [`AIM_GENERATOR_V3_GATE.md`](AIM_GENERATOR_V3_GATE.md) (what the corpus contains) and
[`AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](AIM_TWO_TESTS_AND_CCP_SEPARATION.md) (why two tests; CCP separation).
Items marked **OWNER** need a decision. Numbers marked *proposed* are starting points. All thresholds below must be
frozen by the owner **before** the first full run and recorded in the launch receipt. They are not inherited from
Virginia results.

---

## 1. What this run is, and is not

- One 14-year synthetic AIM run (2031–2044) on `component-variability-v3`, with its own launch receipt.
- It is **not a CCP run**. It produces no cost-curve point and must not be quoted as one. It reads committed outputs only.
- Python is used only after the engine has committed its outputs (approved 2026-12-09 for AIM post-engine work).
  No accounting, posting or CKB logic runs in Python.

## 2. Pass plan and critical path

Reference timings come from the v2 full run (`session-run.tmp/full-synthetic-expanded-20261205/`). Corpus-engine time is from
`RUN_SUMMARY.md` wall-clock events. The other stages are **inferred from file modification times** and are approximate
(file mtimes print one hour later than the logged times in `RUN_SUMMARY.md`; only differences are used). Generation is
the gap between `generation-config.csv` and `generated/STATUS`, so it may include time before the generator started.
They must be re-measured on the bounded fixture and on the full run.

| # | Stage | Producer → consumer | Reference elapsed (v2) | Waits for |
|---|---|---|---|---|
| 1 | Generation (v3 source preparation) | `PhaseTwoCorpus.generate` → raw source files, references, `private/` truth | about 28 min (mtime gap, approximate) | config, v3 gate approval |
| 2 | Input verification | generated receipt check (existing) | not separately timed | stage 1 commit (`generated/STATUS`) |
| 3 | Corpus engine | `run_full_corpus.sh`, 4 lanes: TTL, 2p/2m, chain 3/20/21, views, financial checks | about 18 min (measured, 12:39:29–12:57:45) | stage 2 |
| 4 | Reporting | `run_reporting.sh` | about 21 min (mtime) | stage 3 `FINANCIAL_CHECK_COMPLETE` |
| 5 | AIM feature extraction and models | Python, reads committed views and ledgers | about 5 min for v2 AIM1/3/4 scripts (mtime). Model arms add time (§6, §7) | stage 3 for views; stage 4 only if a script needs reporting output |

**Critical path:** 1 → 2 → 3 → 4 → 5. The engine stages and their lane parallelism are unchanged from v2.

**What can start earlier:**
- Per-year work in stage 3 already overlaps through 4 lanes. No change.
- AIM stage-5 scripts that read only `corpus/VIEWS/*` and `corpus/FYnn/*` can start when stage 3 commits. They do not need
  stage 4 (reporting). The v2 launch script waited for stage 4 first. **Proposed:** start stage 5 after stage 3, and verify
  by listing exactly which paths each script reads. **OWNER** to approve this change to the v2 ordering.
- Model fitting for Loss (structured learner) is bounded tables and can run while reporting is still running, on the same
  machine under the admission rules (CPU and memory shared with stage 4).

**Serial stages and why:** 1 → 2 → 3 is data dependency (the engine needs the full committed input set for its partition).
Stage 4 needs the corpus checks. No single-worker fan-in is added. **New physical passes: none** (gate §9). No added
external sort, detail reread or global barrier. If implementation needs one, stop and get approval.

**Physical pass table (to be filled and compared with the fixture):**

| Pass | Producer | Consumer | Input / key order | Full read | Sort / spill | Output / receipt | Commit waited for |
|---|---|---|---|---|---|---|---|
| Source preparation | generator | TTL | config → raw CSV per FY | 1 write | existing `CorpusExternalSort` | `generated/STATUS` | none |
| Engine chain | TTL … views | views, ledger | existing sort contract | existing | existing | `FINANCIAL_CHECK_COMPLETE` | stage 2 |
| AIM feature reads | views, LDGR | Python | view order | one bounded read per table | none | feature tables | stage 3 |

Any row that differs from v2 beyond data volume must be explained before launch.

## 2a. Scale reference (corrected 2026-12-10)

Earlier drafts quoted small-scale timings as if they described the full corpus. They do not. Measured scale points:

| Run | Source | Components | `5v` records read | Rows in survival view | Views pass wall | Corpus wall (start to end) |
|---|---|---|---|---|---|---|
| Synthetic v2 | `session-run.tmp/full-synthetic-expanded-20261205` | 10,000 | 4,789,872 | 392,517 | 103 s (12:48:30 to 12:50:13) | corpus phase about 18 min |
| Synthetic rehearsal | `session-run.tmp/paper1-monthly-40000-20261205` | 40,000 | 19,173,882 | 1,568,930 | 658 s (01:51:52 to 02:02:50) | 57 min (01:35:41 to 02:32:20); 154 GB on disk |
| Virginia full | `data/test_evidence/corpus_runs/run_20261111_014229`, `_064052`, `run_20261115_135310` | n/a (real) | 224,072,410 | 773,380 vendor rows (audit register, a full-corpus `5v`) | 1,556 s, 1,701 s, 2,019 s | 2 h 16 min, 2 h 22 min, 3 h 12 min |

Notes. Wall clock is `views_start` to `views_end` in `corpus_wallclock.csv`. The reported `elapsed_s` in the `RESULT` line
is shorter (62 s against 103 s at v2; 209 s against 658 s at 40,000), so this table uses wall clock. `CURRENT_RESULTS.md`
gives 1,285 to 1,696 s for the Virginia `5v` step itself. The 2026-12-02 run (`run_20261202_082648`) shows a views pass of
about 2 hours and no `corpus_end` line. I have not investigated why. The v2 synthetic run is about 2% of Virginia scale in records
read, and the 40,000-component rehearsal is about 9%. Reporting and generation times are not in this table.

**Consequences for this plan:**
- The earlier "about 80 minutes for the whole chain" applies to the 10,000-component run only.
- At Virginia scale a posting-side rerun of the view pass is about 30 to 35 minutes, and a full engine run is hours.
- The cheap-rerun policy (view contract, `AIM_VIEW_CONTRACT.md`) holds at synthetic scales used for development. It is a 30-minute decision, not a free one, at Virginia scale.
- Learner inputs stay small at any scale. Survival-view rows were 0.4M, 1.6M and 0.8M across the three points, so selection
  (§7a) works on bounded tables regardless.

**Owner direction 2026-12-10: no cut-down calibration run.** The bounded fixture tests the code and the controls. One full
14-year run then produces the result. The earlier development-seed / confirmation-seed idea is replaced by the held-out design
in §2b, which needs no second corpus run.

**Scale of the full run (OWNER to confirm).** Recommendation: **40,000 components** (about 19M records read by `5v`, about 1
hour corpus wall, 11-minute views pass). It is the largest scale this machine has run end to end in the current layout. The
10,000-component run is the lower bound.

**Disk (measured 2026-12-10 03:5x MST, `df` on `/System/Volumes/Data`): 932 GiB total, 852 GiB used, 60 GiB free.** Owner
target: about 450 GB free after cleanup, with Gold results and code kept. Nothing has been deleted. Measured candidates
(`du`, 2026-12-10):

| Path | Size | What it is | Note |
|---|---|---|---|
| `~/workspace/va_fresh_root/output_full` | 136 GB | a Virginia full-corpus output tree | check against Gold before deleting |
| `~/workspace/va_fresh_root/VARawFiles` + `VAPOData` | 36 GB | **raw Virginia source** | the starting point per owner; **keep** unless a verified copy exists elsewhere |
| `~/workspace/va_control_root` | 26 GB | control-run inputs and outputs | check |
| `session-run.tmp/paper1-monthly-40000-20261205` | 154 GB | 40,000-component rehearsal (91 GB is reporting) | cited as rehearsal evidence; its receipts are small |
| `session-run.tmp/full-synthetic-expanded-20261205` | 35 GB | v2 10,000-component run | cited in 8 files; v2 baseline for regression |
| `session-run.tmp/ccp-aim-bounded-inputs-20261206` | 35 GB | bounded CCP/AIM inputs | check |
| `session-run.tmp/phase2_measured_v2_20261130` | 17 GB | phase 2 measured run | cited in 14 files |
| `session-run.tmp/qilm_monthly_engineering_20261130`, `phase2_measured_20261130` | 12.5 GB | older runs | check |
| `~/Library/Caches` | 19 GB | system caches | safe to clear |
| `~/Library/CloudStorage/OneDrive-Personal/LedgerLabOutputs-Gold` | 5.2 GB | Gold results | **keep** |
| `~/workspace/three_model_env` | 2.2 GB | Python venv and model cache | keep for the Prior arms |

`session-run.tmp` is git-ignored (`.gitignore:21`), so git does not protect any of it. 6 local commits in `ledger-lab` are not on
the remote, and 15 uncommitted files exist, so push or commit first. The listed paths sum to about 540 GB, so reaching 450 GB free
(852 GiB used now, so about 400 GiB must go) is feasible without touching Gold or the raw sources. The exact deletion list is the owner's decision.
Before deleting any run directory, its small receipts (`RUN_SUMMARY.md`, `corpus_totals.csv`, manifests, `*.sha256`) should be
copied to `data/test_evidence/`, since docs link to them.

**Space for the v3 run (estimate from the rehearsal, not measured for v3):** about 63 GB for generated plus corpus, and about 91
GB more if reporting runs. A 40,000-component run therefore fits in about 150 GB.

## 2b. Many views, one pass, held-out confirmation

Owner direction: the cost of an extra view is very small, so emit **many design variants of the learner views in the one
posting-side `5v` pass**, and choose among them as we learn. The outputs already exist when we need them.

Why this is acceptable and what it needs:
1. **Same pass, not a new one.** All views are accumulated in the existing pass over `SortedJE*`. No new sort and no new
   detail read. Marginal cost per view is not being measured (owner decision 2026-12-10): it only matters if a view approaches
   tens of millions of rows, which is useless for training. Keep every view to learner-sized output.
2. **Declare the view set before launch.** The list of variants (grain, column sets, window lengths, bucketing) goes in the
   launch receipt with a checksum. Views added after the run need owner approval as a new pass (view contract §3 rerun policy).
3. **Choosing among the predeclared views still needs a held-out set.** Declaring the views before the run fixes the data. It
   does not fix which view we pick after scoring them. Picking the best of many on the same rows gives an optimistic score.
   The risk is narrow (it affects the reported number, not the corpus) and the cost is a hash split we already need:
   - **Development vendors:** a fixed hash share of vendors (*proposed* 70%) plus years up to the validation window. All view
     comparison, design choice and threshold tuning use only these.
   - **Confirmation vendors:** the remaining hash share, and the last two outcome years. Touched **once**, after the view
     and learner choices are frozen and written to a file with a checksum.
   - Report every view tried and its development score, not only the chosen one.
4. **Planted cases fall in both halves** by construction (gate §4.4 and §4.5), so confirmation retains pair members, signalled
   exiters and null vendors.
5. **Task-agnostic rule still applies** (§7a item 11): variants differ in design, not in precomputed answers.
6. **Prior arms.** Only the compact variants are rendered to text, and only after the view is frozen on development data.
   Time cost, not corpus cost, bounds this (§7).

## 3. Launch gate

1. Owner approves the v3 gate and this plan, and freezes the thresholds in §6 and §7.
2. Scala tests pass on the build to be frozen; v2 regression fixture reproduces its baseline manifest byte for byte.
3. Named bounded fixture (§4) passes all positive cases and fails all must-fail cases.
4. Fixture observations (reads, spills, stage receipts, stage times) are compared with §2 and recorded.
5. Launch receipt (§5) is written **before** the run starts.
6. Disk and memory admission as in v2 (`scripts/job_admission.sh`), with free disk recorded.

An unexplained extra pass, a missing control, or an unrecorded identity blocks launch even if outputs look right.

## 4. Bounded fixture: `aim-v3-fixture-1`

**Proposed:** 400 components, 6 years (2031–2036), 4 agencies, 4 classes, 20 planted pairs, 15 signalled exiters, 30 null
vendors. The size is chosen to run in minutes and to contain every structure type at least once.

Positive checks: all gate §7 controls 1–8 and 10, plus the model scripts run end to end on the fixture (smoke only; the
fixture is too small for model claims).

**Must-fail cases (each must stop at its named control):**

| Case | Change | Control that must fail |
|---|---|---|
| F1 | One pair has totals differing by 0.01 | Gate §7.4 |
| F2 | One vendor assigned an agency absent from the reference files | Gate §7.6 |
| F3 | One annual budget off by one cent | Gate §7.3 |
| F4 | A truth file copied into an engine-scanned path | Gate §7.8 |
| F5 | v2 config with a changed seed | Gate §7.1 (manifest differs from baseline) |

A run with any must-fail case passing blocks launch.

## 5. Launch receipt contents

Identities: git commit and clean-tree check, frozen build checksums, config and `structure_manifest.csv` checksums, seed,
generated-input receipt, AIM script checksums, dependency freeze (Python, scikit-learn, and for Prior arms torch,
transformers, peft and model revision). Hardware, free disk, admission settings. Stage start and end times and per-process
memory high-water marks where available. The pass-plan comparison with the fixture. Frozen thresholds and the
random seeds for splits and bootstraps. The statement that this is an AIM run and not a CCP point.

## 6. Loss test protocol

**Claim:** posted balances do not determine outcomes that event history does determine.
**Substrate:** no language model. Structured learner (`HistGradientBoostingClassifier/Regressor`, fixed settings).
Same rows, same split for all arms.

**Arms:**
- **B (balances):** features from posted balances only (annual totals per agency/vendor/family, tenure, agency).
- **E (events):** B plus event-history features (event count, size dispersion, month profile, trend in the last
  two years).
- **C (control):** B with row-shuffled event features added (same width as E, no information). Detects extra-capacity gains.

**Outcomes:** vendor exit (survival, 1-year-ahead), and the planted-pair outcome rule.

**Evaluation windows:** train on the earliest years, validate on the middle, **hold out the last two outcome years**. Rolling
windows for the survival task (7 windows as in the AIM2 lock where applicable). Paired cluster bootstrap by vendor.

**Predeclared acceptance (proposed, OWNER to freeze):**
- *Planted pairs:* B cannot separate pair members (AUC within 0.05 of 0.5 on pair members); E separates them (AUC ≥ 0.70).
  This is the non-injectivity demonstration.
- *Survival on the whole population:* E beats B by a C-statistic gain whose 95% bootstrap interval excludes zero, and C
  does not.
- *Null vendors:* E does not beat B on null vendors (interval includes zero). Reported false-positive rate on null vendors
  ≤ 5%.
- *Forecasting (AIM2 registered once, here):* next-year agency expenditure, RMSE of E at least 5% better than B on average
  across the windows with permutation p < 0.05, and the mix-shift feature set recovers the planted link. The naive last-year
  baseline is always reported. Acceptance is relative to it, not only to B.

A result that fails its criterion is reported as failed. No criterion is changed after seeing outcomes.

## 7. Prior test protocol

**Claim:** with the same evidence, a language-prior text learner follows wording; a typed-number learner does not.
**Held fixed:** evidence, task, rows, split. The substrate is the same for every arm.

**Arms (same underlying records):**
- **P (prose):** each record as a sentence, numbers as words/text.
- **T (labeled tuples):** `field=value` text with numbers as text.
- **N (native typed):** numbers as typed quantities, no language prior (structured learner or small numeric network).
- **Q (quantity-shuffle ablation, at test time):** P and T inputs with their numbers permuted within the test set. If accuracy
  barely falls, the model is not reading the numbers.
- **K (trained-capacity control):** same text encoder with randomly initialized weights, to separate pretrained prior from
  trained capacity.

**Planted wording:** vendor-name token groups link to the outcome in the training window and not in held-out windows
(gate §4.6). The true signal sits in the numbers in every window.

**What it measures:**
1. **Wording reliance:** drop in P/T accuracy from training windows to held-out windows, against N. Primary
   statistic: change in accuracy across the switch, with a paired bootstrap interval.
2. **Number use:** drop under Q.
3. **Prior versus capacity:** P/T versus K.

**Predeclared acceptance (proposed, OWNER to freeze):**
- P or T accuracy falls across the wording switch by at least 5 points more than N, interval excluding zero.
- P and T fall by at least 10 points under Q while N falls by at least 10 points under its own number shuffle.
- Pretrained P/T exceed K by a margin that excludes zero (otherwise the effect is capacity, not prior).

**Task fit warning.** The 2026-12-09 pilots (Qwen3-0.6B-Base, 1,200 training rows, 1 epoch) did not learn the regression
task (sMAPE 0.94 and 1.45). The Prior test should use a **classification** outcome (exit / no exit) with a small number
of balanced labels, and must pass a **learnability check** on a training-window-only fixture before the full arms run: the
model must beat the majority-class baseline in the training window or the arm is declared not learnable and the result is
reported as inconclusive, not as a null.

**Hardware: decided 2026-12-10 (owner): this machine only.** The Prior test must fit on it and may run for hours.
Machine: 2 physical cores, 16 GB, no usable GPU backend.

*Measured 2026-12-09 (Qwen3-0.6B-Base, LoRA, batch 4):* about 16 s/step at ~85 tokens (tuple-length records) and about
49 s/step at ~272 tokens (prose-length records).

*Arithmetic from those numbers (derived, not measured for the new task):* an 8-hour budget at 16 s/step is about 1,800
steps, about 7,200 record-passes, for all arms together. The Prior test needs at least four trained arms (P, T and a
capacity control K for each), so each gets about 1,800 record-passes. The 2026-12-09 pilot used 1,200 rows and did not
learn. Prose arms cost about 3 times as much per step. A 0.6B decoder with LoRA is therefore **not a good fit** here.

**Proposed sizing (OWNER to confirm):**
1. Use a **small pretrained encoder (about 20–110M parameters) with a classification head**, fully fine-tuned. The outcome
   is a binary exit label, so no text generation is needed. The 2026-11-29 selector pilot also ran a small frozen encoder
   (BERT-tiny, 4.4M parameters) locally.
2. Keep records short: tuple and prose records capped at a declared token length (about 64 and 128 tokens).
3. Time budget: **proposed cap of 8 hours total wall-clock for all Prior arms**, set by the owner. Three seeds if the
   budget allows; one seed first.
4. **Measure before committing.** The learnability check (above) also measures seconds per step for each arm on the
   fixture. The full Prior run starts only if projected total time is within the cap. If it is not, shorten records or
   reduce rows, and record the change before the run.
5. Arms are independent. With 2 cores they run one at a time (or two at a time with 1 thread each). This is a resource
   constraint, not a data dependency. The Prior arms start as soon as the record files are frozen and need no other
   stage to finish. The Loss test runs in minutes and does not wait for them.

**Limit to state in any write-up:** a small encoder carries a much weaker language prior than a large model. A Prior test
here shows whether a pretrained text learner follows planted wording and ignores numbers at that scale. It does not
establish the size of the effect for large language models. A null at this scale is not a null for large models.

This decision gates the Prior test, not the Loss test.

## 7a. Choosing the learner data from the full corpus

The full corpus is too large to hand to any learner, and the Prior arms can take only a few thousand records. The selection
is therefore its own declared step. Rules, all frozen before any model is fit:

1. **Learners read bounded views, never ledger detail.** The unit is a vendor-year row. This keeps the selection from
   adding a physical pass (see the view contract: the event-history columns come from a Scala view in the existing view pass).
2. **Loss test: no selection.** The structured learner takes every eligible vendor-year (about 0.4M vendor-months at 10,000
   components and 1.6M at 40,000, so the events view's vendor-years are fewer still; `HistGradientBoosting` handles this in minutes). Eligible means observable next year and at least two active
   years of history.
3. **Prior test: a declared sample.** The size is set by the time budget, not by taste: after the step-time measurement
   (§7 item 4), N rows per arm = (time cap × share for that arm) ÷ (measured seconds per step) × batch size. N is written
   to the receipt before the run.
4. **Selection unit is the vendor.** All of a vendor's years go to the same side of every split, so no vendor appears in
   both training and test. Membership is a hash of (seed, vendor id), so it is reproducible.
5. **Time splits follow the plan:** earliest years train, middle validate, last two outcome years held out. The wording
   switch year (gate §4.6) falls between train and held-out windows.
6. **Stratify on things known without the model:** outcome label (exit or stay), agency, size band. Train on a balanced
   sample (exits are a minority). Evaluate on two held-out sets: one at natural prevalence and one balanced.
7. **Planted cases are always in the evaluation set.** All pair members, signalled exiters and null vendors that fall in
   the held-out window are included. This uses the truth sidecar, only to decide evaluation membership, and is declared
   here. Training rows are chosen without truth beyond the ordinary outcome label.
8. **Same rows for every arm.** P, T, N and the controls get identical rows and splits, so arm differences are paired.
9. **Never select on model results.** No row is added, dropped or reweighted after looking at predictions or errors. A
   change to the rule after a fit is a deviation and is logged with the reason.
10. **Receipt.** The selection manifest (vendor ids, split, stratum, N) and its checksum go in the launch receipt. It is
    written by a Python script reading only the bounded view, in minutes.
11. **Learner-ready columns come from the existing view pass and must be task-agnostic.** The events view (view contract, `AIM_VIEW_CONTRACT.md`)
    carries the same key columns as the survival view (`vendor_surrogate_key`, so splits reuse it) and generic per-year
    descriptors. It must not carry precomputed task answers, planted-mechanism indicators or truth. The text records for
    P and T and the typed record for N are rendered from the same view row, so the evidence is identical by construction.



**What is judgment, not rule:** the stratification variables and the balance target. The owner confirms them with the
thresholds. The size N is the one number derived from measurement.

## 8. Evidence layout

Outputs go under `session-run.tmp/<aim-run-id>/aim/` (not committed) with a small summary copied to
`data/test_evidence/<aim-run-id>/`: per-test result tables, bootstrap intervals, the frozen thresholds, the fixture
comparison and the receipt. Truth files are read by evaluation scripts only after predictions are frozen and written to
a hash-checked file.

## 9. Order of work

1. Owner decisions (gate §11, §2 stage-5 start, §6/§7 thresholds, Prior encoder size and time cap in §7).
2. Implement under the gate. Run scale and unit tests.
3. Run `aim-v3-fixture-1`, positive and must-fail, and record the pass comparison.
4. Owner reviews the fixture receipt, approves launch.
5. Full run, stages 1–5.
6. Loss results (no LLM needed). Prior results after the learnability and step-time check, within the time cap.
7. Update the track pages and the audit register. Register AIM2 once.

## 10. What this plan does NOT establish

No result. It does not claim planted effects exist in real data. It does not change CCP evidence. It does not
re-run any Virginia analysis, and the Virginia exploratory results remain historical and exploratory.
