# Track D: Primary research experiment
**2026-12-30 05:07:13 AZT (UTC−07:00) — Mode 2 (Learn), Codex: expanded Encoding plan and time budget, no run.** Owner requested a more thorough test of the pretraining/quantity-encoding confound and how much Mac time remains. [MILM Encoding plan](../../docs/MILM_ENCODING_PLAN.md) proposes reusable See Spot prediction analysis (~0.5–1 h), completing Stage 2 (14 outstanding, ~48–65 h), then a Q3 exploratory 2-initialization × 3-input factorial pilot (~8–12 h with matching T controls; ~25–36 h for three seeds including pilot). The current N has a cold-start numeric encoder but shares T's pretrained language backbone; a blank-slate backbone is a separate factor. The See Spot architecture and adaptation recipe are unmatched; confirmatory claims need matched training, validation gate, untouched holdout and measured resources. Nothing launched or changed in code.

**2026-12-30 04:11:41 AZT — Mode 2 (Learn): design note on arm `N`.** Bob, with the owner. `N` differs from `T` only in how numbers are encoded, so it cannot be tested on labels alone (no numbers means the same input as `T`). The See Spot Run used `T` and `P` only and does not test `N`. The like-for-like test is Stage 2 (`P`, `T`, `N`, labels and numbers); 4 of 18 runs done, none for `N`, so no evidence yet that `N` is better. See the [handoff](../../SESSION_HANDOFF.md).


**2026-12-30 04:01:45 AZT — Mode 2 (Learn): See Spot Run finished (24/24); Stage 2 4 of 18 done, paused.** Bob, with the owner. Pretrained `0.6B` vs. Blank-slate (4L/512d) on `q1` and `q3`, arms `T` and `P`, 3 seeds. `q1` (reading check): Pretrained AUC `1.00`, Blank-slate chance (`0.47` to `0.50`). `q3`: Pretrained `0.845` to `0.848`, Blank-slate `0.824` to `0.826`, intervals overlap; numbers carry the signal in both (shuffle drops AUC about `0.32` to `0.34`). Descriptive only; no paired contrast or text-shuffle analysis yet (new Python needs owner approval). Results: [`encoding/results/see_spot_run_20261230/RESULTS.md`](encoding/results/see_spot_run_20261230/RESULTS.md). See the [handoff](../../SESSION_HANDOFF.md).


**2026-12-23 14:22:49 AZT — Mode 2 (Learn): Stage 1 CPU (`0.6B`) passed all 6 runs; 2.5-day unattended Mac run pivoted to Pretrained vs. Blank-slate ("See Spot Run") on `q1` and `q3`.** Bob, with the owner. All 6 Stage 1 runs (`small_q1_{T,N,P}`, `small_q2_{T,N,P}`) passed every `analyze.py gate` check (`rc=0`, `~/enc-stage1/gate/gate.csv`): `q2` AUC `0.786–0.798` dropping to `0.513–0.546` under Q-shuffle; `q1` `T`/`P` AUC `1.000`, `N` `0.574` (small-sample cold-start of `NumEnc` on 821 rows). At the owner's direction, stopped the `P/T/N` Stage 2 run and pivoted to the primary text/pretraining question ("See Spot Run"): added `q3` (`view_agency_class_year_mix.csv`, `96,637` train / `21,407` val / `43,522` test with real `agency` names), `shuffle_text`, and `--noPretrain` (blank-slate Qwen3) to `train.py`; 21 unit tests pass and 5-step `--noPretrain` smoke test passed (`1.60s/step`). Launched `see_spot_run_cpu.sh` (24 runs, ~1.8 days, `PID 17305`, `~/enc-seespot/`). See [handoff](../../SESSION_HANDOFF.md).


**2026-12-17 14:08 AZT — Mode 2 (Learn): pre-cloud preparation; `present_next_year` explained by the data.** Bob, with the owner. In the committed vendor view the flag equals "vendor appears in any later fiscal year" on 100.0% of FY2006 to FY2015 rows and "appears in the next fiscal year" on 87.8%, so it is a retention flag with a misleading name; a mode 1 session should confirm in code and reword `AIM_VIEW_CONTRACT.md` line 29. Added `analyze.py` (Stage 1 gate and Stage 2 cluster-bootstrap contrasts), `grid.sh` (36-run grid, not approved to run) and `PROTOCOL_DRAFT.md` (not frozen) under `tracks/D-experiment/encoding/`. 21 tests pass; no GPU run. See the [handoff](../../SESSION_HANDOFF.md).


**2026-12-17 12:40 AZT — Mode 3 (Scope): recommendation for Papers 3 and 4 CCP evidence, no run.** Bob, for a monograph-side request. Written position in [PAPER34_CCP_SCOPE_20261217.md](PAPER34_CCP_SCOPE_20261217.md): skip the pivot rerun on the CCP snapshot; do the pre-build cell count as a count only (a mode 1 task needing approval); skip a corpus-scale CCP run and defer any intermediate size. No "around the clock" record was found in the repository; the host receipt for the 2026-12-06 CCP timings was not found. Disclosed in the note: earlier mode 2 work in the same session, and unapproved one-off Python reads of reference and timing tables.


**2026-12-17 10:55 AZT — Mode 2 (Learn): Encoding test code and Stage 1 runbook written; not run on a GPU.** Bob, with the owner. `tracks/D-experiment/encoding/` builds two yes/no datasets from committed views, renders arms P, T and N (same learner path) plus the Q shuffle, and trains with LoRA or QLoRA. Nine correctness tests pass; the training script ran end to end only on a tiny random model on CPU. Nothing is known about learning, GPU memory or speed. Open: the vendor view's `present_next_year` disagrees with the derived label on 7.7% of compared rows, the frozen protocol, and model ids. See the [handoff](../../SESSION_HANDOFF.md).


**2026-12-17 08:44 AZT — Mode 2 (Learn), planning only: Encoding test simplified; cloud GPU configuration proposed.** Bob, with the owner. Encode the IL in arms P, T, N and Q and ask two yes/no questions answered from committed view columns (agency-year total rose; vendor present next year). Python and cloud compute approved in principle; the owner is investigating the IBM Cloud account. Nothing built, run or provisioned; no protocol frozen. Open: model family and sizes, same-model N design, agency-name filtering, and how `present_next_year` is computed for FY2008. A closed-file leak (`AIM_RUN_PLAN.md` timing lines, no mechanism content) is reported in the [handoff](../../SESSION_HANDOFF.md).



**2026-12-16 22:45:30 AZT — Mode 1 (Build): posting COMPLETE on Virginia; extract relaunched after an input-bound fix.** Bob, with the owner. 8 of 8 ranges posted, 1,344 `SJE_IL_TIE` lines all PASS, no close files, 208 GiB free. First extract failed on `Input handle bound exceeded: 168 > 128` (fixture has 56 inputs per range, so no test reached it); `--maxInputs` now sized from the plan (`16383e1`); `--relaunch extract` running (PID 22937). Views, inexact-cell counts and month shift not yet measured. See the [handoff](../../SESSION_HANDOFF.md).

**2026-12-16 21:12:29 AZT — Mode 1 (Build): full-corpus relaunch from posting is running.** Bob, with the owner. `--relaunch post` on `enriched_full_20261216_r2` at commit `b1253d6` (PID 94210), reusing the kept `prep/` and `enriched/`. At 21:12 AZT: 131 `SJE_IL_TIE` lines, all PASS; no closes written; no failure markers; 219 GiB free. Extract and views not yet reached. See the [handoff](../../SESSION_HANDOFF.md).

**2026-12-16 18:13:36 AZT — Mode 1 (Build): day-one flow built and tested on fixtures; run prepared for a new session.** Bob, with the owner. Posting writes no monthly closes and carries an `SJE_IL_TIE` that fails before publish; extract reads `LDGR` only (new `LedgerViews`); views A B C D F G take the ledger period; View E and the event records are not produced in this flow. `sbt test` 473 passed; the parallel and relaunch fixture tests pass; ledger views equal the SJE-fed views byte for byte on the fixture. Not launched on Virginia; inexact C min and F stddev cells and month shifts are unmeasured there. See [DAY_ONE_RUN_PREP_20261216.md](DAY_ONE_RUN_PREP_20261216.md) and the [handoff](../../SESSION_HANDOFF.md).

**2026-12-16 14:25 AZT — Mode 1 (Build): relaunch added to the unattended driver; View E docs removed.** Bob, with the owner. `run_unattended.sh --relaunch sje|post|extract|report` (with `--only`, `--fresh`) resumes from committed units and sets old receipts aside. `extract` is split into `extract` and `report` (receipt boundary only). `scripts/test_unattended_relaunch.sh`: 33 assertions PASS on the bounded enrich fixture, views byte-equal after every relaunch, three must-fail cases. Two View E docs removed, links fixed. Not relaunched on Virginia; the day-one flow (no closes, tie in posting, extract from `LDGR`) is not built. See the [handoff](../../SESSION_HANDOFF.md) and contract §9.

**2026-12-16 12:05 AZT — Mode 3 (Scope): day-one flow specification written for the second full-corpus run.** Bob, with the owner. Views A, B, C, D, F and G and the AIM tables can be produced from the IL alone. Posting writes no monthly closes and carries the SJE-to-IL tie. Extract reads `LDGR` only. See [DAY_ONE_FLOW_SPEC_20261216.md](DAY_ONE_FLOW_SPEC_20261216.md). Nothing built or run.


**2026-12-17 05:16 AZT — Mode 1 (Build): pivot-theorem fixture run (claim 2).** One SJE read emits IL, GL and a vendor-keyed subledger; CAR rounds 1 to 4. The IL answered every pivot question with no rebuild or extra SJE read; the GL answered none from its key. Structural check only; not a cost measurement (cost is answered by CCP). Complete as it stands. See [PIVOT_THEOREM_FIXTURE_20261217.md](PIVOT_THEOREM_FIXTURE_20261217.md).

**2026-12-16 11:36 AZT — Mode 3 (Scope): Phase 2 concluding plan recorded.** Bob, with the owner. The IL is the substrate as an analytical choice, not a measured MILM winner. Work in order, none started: a simple pivot-theorem test with no MILM; a redesigned full-corpus flow (SJE into posting once, all reporting from the IL in extract); then Encoding on the IL. View E and "IL plus event sequence" are to be retired, pending the owner's yes on each affected document. The stopped full-corpus run is recorded as evidence. See [PHASE2_CONCLUDING_PLAN_20261216.md](PHASE2_CONCLUDING_PLAN_20261216.md). No run, build or engine edit; nothing deleted or moved.


**2026-12-16 10:30 AZT — Mode 3 (Scope) work started inside Track D: is the full-corpus run a day-one stream built in day-two shape?** Bob, mode 1 session writing for mode 3. The enriched full run is stopped mid-posting at the owner's request. The owner's position is that transactions are the highest-information substrate, balances derive from them, and the IL is an efficiency choice that pays off from day two. See [MODE3_SCOPE.md](MODE3_SCOPE.md) and [DAY_ONE_DAY_TWO.md](DAY_ONE_DAY_TWO.md), which carries a reasoning plan for the next session. No new experiment, test or run.

**2026-12-15 17:12 AZT — Item D (enrichment) built and run on a bounded fixture; full-corpus profile written; nothing launched.** Bob, mode 1. Enrichment stages `enrich-<yy>` run inside `scripts/run_unattended.sh` (generate, then verify) before prep; three Scala controls pass and their must-fail cases fail; 18 checks in `scripts/test_unattended_parallel.sh` pass; full `sbt test` 459 passed, 0 failed. Profile `profiles/enriched_full.profile`. **Open:** owner decision on the payroll-rule scope (the rule matches the exact word PAYROLL only), invented (unfitted) replacement parameters, the audit, and launch (F). See [`SESSION_HANDOFF.md`](../../SESSION_HANDOFF.md).

**2026-12-15 13:30 AZT — Unattended driver and partitioned views built; bounded fixtures pass; nothing launched.** Bob, mode 1. `scripts/run_unattended.sh` ran a 400-component, four-year fixture to `RUN_COMPLETE`. `scripts/test_unattended_parallel.sh` passes: concurrency 4 for prep, posting and extract; all eight view files byte-equal a single-JVM `5v`; a removed range commit makes the driver write `FAILED`, exit non-zero and never write `RUN_COMPLETE`. Views A to G and R now come through the partitioned path (`5w`). **Not done:** enrichment stages 2 and 3 (item D, its generation pass needs owner approval), extract/posting overlap (needs an incremental plan), the full-corpus profile values, and launch. Details in [`SESSION_HANDOFF.md`](../../SESSION_HANDOFF.md) and [`docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md`](../../docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md).

**2026-12-15 03:40 AZT — View E launch: fixture verified, synthetic full run live, Virginia pending.** Generation + investigation session. `5v` now reads only `SortedJE*.csv` (commit `9fc1386`); View E fixture checks and an order-guard must-fail passed. Synthetic supplement generated at 40,000 components and launched through `run_full_corpus.sh` (expanded layout) at 03:21:54 AZT; 10-year run in progress. Virginia (legacy layout) waits for it. Evidence and receipts: `data/test_evidence/view_e_launch_20261215/`. Scale is a Bob proposal, not an owner decision. See [`SESSION_HANDOFF.md`](../../SESSION_HANDOFF.md) for how to monitor and stop.


**2026-12-15 00:36 AZT — View E implemented and unit-tested; not yet run on a fixture.** Development session. `view_vendor_year_events.csv` is written by the existing posting-side `5v` pass (no new physical pass), with in-process controls and receipt counts. `sbt test`: 436 passed, 0 failed. Launch plan and the one bounded exercise awaiting owner approval: [`docs/VIEW_E_LAUNCH_PLAN.md`](../../docs/VIEW_E_LAUNCH_PLAN.md). Nothing is authorized to launch.


**2026-12-14 15:30 AZT — Encoding synthetic generator built and run through the engine on a bounded fixture.** Profile `component-variability-v3` (2,000 components, FY2031–FY2040) passed source checks, the expanded-layout engine pass and its controls; v2 output is byte-identical. Generation-session detail is in the closed `docs/restricted/` page, so a blind session must not open it. Not done: View E, a full-scale run, manifest verification of a full corpus. Nothing is authorized to launch. See the [handoff](../../SESSION_HANDOFF.md) and [data design §8](../../docs/MILM_ENCODING_DATA_DESIGN.md).

**2026-12-14 10:43 AZT — Substrate close-out pending with Bob.** The [handoff](../../SESSION_HANDOFF.md) corrects the missing-interval claim and gives the evidence for the close-out. Encoding remains open. No new experiment was run.

**2026-12-14 follow-up.** Start with [the research question and Bob's measurement objection](../../docs/PHASE_2_RESEARCH_QUESTION.md). The immediate discussion concerns what Phase 2 has taught us about discovery and judgment, including the limits of what the two experiments can demonstrate.

**2026-12-14 — MILM paused after the FY2011 ranking read.** No marks recorded. Read the [second opinion for Bob](../../SESSION_HANDOFF.md) and [card audit](../../docs/VERIFICATION_AUDIT_REGISTER.md#fy2011-card-review) before interpreting the cards. The [proposed finish](../../docs/MILM_STRUCTURAL_LOSS_DESIGN.md#phase-2-finish) keeps the three Substrate legs followed by the three Encoding legs. Neither a winning substrate nor improved management decisions have been established by this read.

**2026-12-07 — Repository checkpoint.** Research runs are paused for
repository review and contributor onboarding. The
[root checkpoint](../../STATUS.md#current-checkpoint) is the entry point.
The completed CCP evidence and prepared AIM inputs remain available.
The interactive MILM checkpoint is in the [session handoff](../../SESSION_HANDOFF.md#2026-12-07--milm-interactive-checkpoint).
The next platform work is the [fund-balance discipline case](../../docs/AIM_RETAINED_OUTPUTS_ASSESSMENT.md#first-metric-informed-discipline-case).

See the [next-session plan](../../docs/NEXT_SESSION_PLAN.md) for the current
Phase 2 sequence. The [document catalog](../../docs/DOCUMENT_CATALOG.md#supersession-decisions)
records the completed supersession and duplicate review.

**2026-12-06 — Retained corpus comparison queued.**
Commit `821d774` adds the receipt-based sequence and moves the corpus
keep-awake assertion before admission. A pinned four-lane launch under
`session-run.tmp/paper1-monthly-40000-20261205/retained-sequence-20261206/`
waits for the running report to commit, then runs preliminary monthly
posting, annual posting and the right-wall build on the already verified
synthetic journals. Monthly posting must reproduce the retained ledger
digests. Annual posting must match monthly signed movement controls.
The old four-run driver's left-wall replay remains outside this queue.

**2026-12-06 — Independent implementation exercise.**
The [candidate brief](../../docs/COLLABORATOR_CORRESPONDENCE.md#thread-independent-workflow-implementation-exercise)
starts at the Thursday morning commit that already records GERS-005. The
reviewer scorecard is in a disconnected local bundle. The implementing
agent receives the pinned checkout and functional brief. The reviewer
receives the submitted commit, held-out inputs and scorecard after freeze.
The exercise has not been sent or scored.

**2026-12-06 — Reporting dashboard layout.**
The top summary groups the elapsed clocks and corpus statistics in one
card grid.
The summary shows overall reporting state. Below the collapsible SJE
generation and posting detail, each partition shows extract status,
elapsed time and partial-sort progress. Cross-partition reduction has
its own row.

**2026-12-06 — First follow-up after the monthly corpus pass.**
Remove the mandatory post-posting reconciliation reread and external sort
before the next corpus launch. Keep the source-to-SJE and annual envelope
controls in the existing passes. The [ordered work list](../../TODO.md#immediate-follow-up-after-the-current-monthly-corpus-pass-track-d)
also covers duplicate admission, repeated journal reads, control and reporting
barriers, and the alternate launcher.
The corpus launch gate in `AGENTS.md` requires a pass-plan comparison and
fixture evidence before scale launch. Add executable enforcement during
the post-run work.
The owner stopped the serial reporting attempt after corpus completion.
Reporting follow-up now calls for one extract per IPID partition on shared
lanes and the
[partitioned view delivery contract](../../docs/CKB_LAYER_EXECUTION_MODEL.md#views-across-ipid-partitions).
The owner approved a one-time ordered recovery of the retained files.
The recovery fixture ran five partitions through two lanes and produced
byte-identical cross-vendor totals to the serial fixture. For the retained
run, the continuation uses eight IPID partitions and four extract lanes.
The remaining restart and annual gates are in the [checklist](../../TODO.md#reporting-restart-checklist).
The remitter generator now writes IPID order and preserves TTL delivery
ordinals. The recovery fixture with an unsorted legacy reference matched
serial totals. All 36 focused tests passed. The approved recovery committed
the retained corpus to the IPID catalog and reporting started with four
active extracts and four queued partitions.
Expanded annual posting passed a focused fixture with one journal open,
annual balances, matching reports and write/read checksum controls. The
two-year launcher fixture also passed monthly and annual with 224 source
records and 448 SJE legs, without the standalone reconciliation detail
files. Monthly inline controls matched the standalone fixture oracle byte
for byte. A changed SJE description failed the posting fingerprint.
The retained annual driver also passed on five IPID/year partitions, posting
from the existing journals with a checksum checked during the read and
matching the monthly fixture's cross-vendor totals. The production annual
launch has not started. Native IPID delivery on fresh corpus runs is still
open.

**2026-12-06 — Monthly scale rehearsal launch delay diagnosed.**
The 40,000-component rehearsal entered the measured corpus at 01:35:41
Arizona time. Its verified synthetic inputs were ready at 00:46:27. The
macOS power log records 46m50s asleep during the 49m14s handoff, before
the corpus launcher's keep-awake assertion. The dashboards now label
handoff wall time separately from measured corpus elapsed time.

**2026-12-05 — Synthetic contract generation and SJE binding verified.**
The generated source bundle includes a dated contract dimension, a
source-locator assignment table and per-source sequential delivery files.
The two-year fixture generated 152 contracts for 224 source events.
Scala TTL applied the exact assigned contract to all 448 SJE legs.
Both GL outputs match the same-source baseline, and all annual
envelopes pass. Evidence is in
`session-run.tmp/synthetic-contract-handoff-fixture-20261205/`.
The expanded IL key and embedded measure layout remain pre-launch work.

**2026-12-05 — Generation envelope reconciled to nominal journal detail.**
The [control relationship catalog](../../docs/SYNTHETIC_CONTROL_RELATIONSHIPS.md)
defines the annual family-level envelopes and the signed nominal SJE rollup.
The corpus financial check writes expected, actual and delta during its
existing detail read. All six FY2031–FY2032 fixture controls passed. A
USD 1 change to both legs of one revenue pair kept its net balance at zero
and correctly failed the annual revenue control.

**2026-12-05 — Synthetic preparation has a separate launcher boundary.**
`run_phase2_corpus.sh --generate-only` stops after source generation and
source checks. Its manifest receipt hands off committed fictional source
inputs to a separate corpus run. Source preparation is outside the cost
measurement. SJE transformation, where required, is inside the corpus
run, and the process profile controls whether those SJEs are persisted.
The flag was checked with a stub Scala launcher and no full generation or
corpus job was started.

**2026-11-30 13:07 UTC — QILM Phase 2 fixture built and verified.**
`QilmPhase2Fixture` (Scala, test-scoped) generates exploration-task populations
from the accepted Phase 2 `relationships.csv`. Design: for each of 5000 vendors,
a 5-year window (FY2031–FY2035) produces 4 annual change-step children per
branch. Branches: `period` (combined), `vendor` (COMMITMENT-only), `agency`
(EXPENSE_PAYMENT-only), `none`. Task: which event-type annual change-step deviates
most from the vendor's own 3-step historical average?
Answer distribution (10,000 questions): vendor 48.5%, agency 41.9%, none 7.6%,
period 2.0% — real financial diversity, not degenerate.
Fixture root contract: root = last period-step (FY2034→FY2035); verify() confirms.
191 Scala tests pass (3 canceled unchanged), including 7 new QilmPhase2FixtureSpec
tests. `scripts/run_qilm_phase2_pilot.sh` launcher written.
Fixture output: `session-run.tmp/phase2_qilm_fixture_v1/FIXTURE_COMPLETE`.
Next: set up Python environment and run `run_qilm_phase2_pilot.sh` to train
and score the branch-selector model on Phase 2 real financial populations.
See TODO.md QILM scorer item and SESSION_HANDOFF.md.

**2026-11-30 Phase 2 measured run v2 — COMPLETE (replicate 1, Intel Mac).**
All 14 financial years (FY31–FY44) and their 14 report sorts passed rc=0.
Joint validation gate passed all three concurrent stages: financial_checks
rc=0 (682s), reporting rc=0 (931s, 4 workers), connected_checks rc=0 (13s).
Immutable input hashes verified. `VALIDATION_COMPLETE` written.
Timings (commit `3fcdfe5`, frozen jar `044bcae`, host Intel Mac i7-5557U 3.1 GHz,
4 CPU, 16 GiB, AC power, single replicate): financial total 706s (11.8m),
joint gate wall 1127s (18.8m), total run wall 2611s (43.5m). Longest extract
worker: 813s (worker 1). Report outputs at
`session-run.tmp/phase2_measured_v2_20261130/validation/report/`.
Limits: single replicate — cost cannot be quoted before three; orchestration
overhead recorded as stage walls but not separately calibrated; no SJE upload.
Next: QILM aggregate-evidence view-building from this output.



**Adaptive sort design recorded.** Fused delivery should supply source-file
sizes before streaming. The Scala sorter will estimate expansion, request
resources from a live shared budget, and choose its memory and spill plan.
[Open design task](../../TODO.md#cost-graphs-track-d--ccp).

**Remaining assigned-corpus engineering years launched.** FY2032–FY2044 run under shared admission at E:/ledger-lab-assigned-engineering-044bcae. The driver schedules four financial jobs and up to three independent reporting sorts, triggered by each year's committed posting marker. FY2031 is reused from its successful engineering run. Expanded reporting remains a subsequent stage.

**2026-11-30 Phase 2 measured run v2 launched (parallel yearly sorts, macOS admission fixed).**
The serial-sort run (`phase2_measured_20261130`) was stopped after FY31–FY44
financial processing completed; its joint validation gate exited immediately
due to two bugs: (1) bash 3.2 empty-array `words[@]` under `set -u` in
`job_admission.sh`, and (2) macOS `vm_stat` counting only free+speculative
pages (~360 MiB) as available, far below the 2 GiB job + 4 GiB reserve
default. That run is marked INVALID and retained as a failed attempt.
Fixes committed at `72a604a`: `job_admission.sh` now includes inactive and
purgeable pages in the macOS available count (matching Linux `MemAvailable`);
the bash 3.2 guard was added; a new driver `run_phase2_measured_v2.sh` starts
each year's `ReportingSort --workerMode` in the background after its financial
year commits (up to 2 concurrent sorts), passes all 14 as `--preparedSortPaths`
to the joint gate, and hard-checks for `VALIDATION_COMPLETE` before writing
`STATUS=complete`. Reasoning recorded in `docs/VERIFICATION_AUDIT_REGISTER.md`
under "macOS admission available-memory model". The v2 run is active at
`session-run.tmp/phase2_measured_v2_20261130` on commit `72a604a`, FY32
in progress at session end. Dashboard: `/tmp/phase2_measured_view.sh`.

**2026-11-30 Phase 2 measured run (replicate 1) declared; QILM engineering pre-run stopped.**
Owner decision: because the regenerated Phase 2 population and frozen build were ready, the
monthly FY31-FY44 run is restarted as a MEASURED run on a quiet host (owner idle during the
run), not an engineering-only QILM test. The earlier engineering attempt
(`session-run.tmp/qilm_monthly_engineering_20261130/output`, FY31-FY35 committed, FY36
partial) was stopped by owner request; it was run while the host was in interactive use and
is retained as an unmeasured pre-run, not a cost point.
Declaration (AGENTIC_ARCHITECTURE_GATES): workload `fictional-phase2-v1` wholly generated,
2,394,936 financial sources, 280,000 responsibility sources (inputs read-only, from the
generation of 2026-11-30, frozen `044bcae` jar; `02-foundation`, `scripts` and
`data/synthetic` are identical between `044bcae` and the launch commit). Financial path:
`run_pipeline.sh` steps `ttl,2p,2m,3,20,21`, `--ttlType B`, monthly, CCP2, materialization
`persist-sjes`, one fiscal year at a time (sequential), compiled Scala on the frozen
classpath. Joint gate: `run_phase2_validation.sh` with 4 report workers, financial control and
reporting concurrent, then `ConnectedViewsCheck`. Controls: per-year reconciliation, financial
check, report reconciliations, input/runtime/driver hash verification. Evidence root:
`session-run.tmp/phase2_measured_20261130` (driver, stages.csv with per-stage start/end/rc,
host snapshots and 15 s host/load/free-disk samples, per-process `time -l` logs). Limits:
single replicate (cost cannot be quoted before three), Intel Mac with 4 CPUs and 16 GB,
orchestration overhead is recorded as stage walls but not separately calibrated, no SJE
upload. QILM views are built from this output afterwards and are not part of the measured path.

**2026-11-30 Phase 1 derived-tree retirement executed (owner-approved).** Freed ~327 GiB
(139 -> 466 GiB free). Deleted: `phase2_fused_reporting_v2`, `phase2_fused_baseline_v1`,
`phase2_full_v6`, `corpus_admission_20261115` and `_receipts_v2`, the phase2 admission,
combined-profile and reporting probe roots, `retained_phase1_evidence_v1/historical_report`
(controls/metadata/hashes kept), `~/workspace/universal_ledger_data`, and
`va_fresh_root/output_*`. Kept: original VA raw data (`va_fresh_root` raw/PO/reference files),
`va_control_root` and every control path (untouched; no control references to the deleted
trees found), OneDrive Gold and Q2-Development, all git-tracked files. Registered reporting
worktrees removed with `git worktree remove` (branches `phase2-reporting-*` and
`auto-dashboard-20261113` still exist). Tree inventory and per-tree free-space log:
`data/test_evidence/phase1_retirement_20261130/`. Regenerated synthetic population finished
(`GENERATION_COMPLETE`; 2,394,936 financial sources, 280,000 responsibility sources, 985 s,
674 MB peak RSS); early and later inspections also completed with no errors.


**2026-11-30 QILM monthly engineering run: preparation, generation started (Intel Mac).**
Owner requests a new monthly FY31-FY44 run over a regenerated synthetic population to
build and test QILM with the new aggregate-evidence views. Engineering test only; not
measured, not a cost point; SJEs are not uploaded. Decisions: regenerate (generated-only,
no reused activity), financial control and reporting in parallel, 4 workers. Owner
approved deleting the old three-way `report/` (78 GB; inventory
`data/test_evidence/reporting_three_way_20261117/completion/deleted_report_inventory_20261130.tsv`,
hash receipts retained). At `044bcae` the Scala suite passed 184 tests (3 canceled: two
Windows-only, one needs an external fixture) and the unchanged FY03 smoke passed
(442 ledger rows, zero sum). Runtime jar and libraries are frozen with hashes. Synthetic
generation was launched and was still running at handoff; financial processing, the joint
control/reporting gate and verification are not started. The combined historical corpus
cannot use `run_phase2_validation.sh` (its check expects only the generated pairs), and the
old v2 `report_order` lacks origin sidecars, so neither is reused. Root and next steps:
`session-run.tmp/qilm_monthly_engineering_20261130/HANDOFF.md`. A new session was chosen
before the full run for clean context.
Owner then directed a Phase 2 fresh start: Windows results are not important and code may
be rebaselined; keep the original VA raw data; do not affect the control; free about 400 GB
by retiring Phase 1 derived trees; reuse the running generation only if it matches a
same-seed regeneration, otherwise regenerate. Plan and deletion list (not executed; awaits
owner "go"): `session-run.tmp/qilm_monthly_engineering_20261130/PLAN.md`.



**Windows assigned FY2031 engineering pass completed.** The fused process posted 13,850,802 journals and produced 1,105,396 ledger rows. Row conservation and all 364,216 GL keys passed. The source and combined journal row counts match the retained FY2031 counts. This is engineering evidence under the exploratory profile.

**Owner direction, 2026-11-29:** Windows runs are engineering runs. Exact
archive replication is deferred to the Mac. The FY2003-to-FY2031 fused
engineering run started from the prepared historical and wholly generated
inputs. Its explicit exploratory profile skips historical archive digest
comparison while enforcing journal-pair balance, posting row counts and
GL conservation against live source observers. The three-column dashboard
tracks the active year. Log: session-run.tmp/assigned-corpus-rebuild/fy31-exploratory.log.

**Assigned corpus rebuild started.** Scala produced historical reference and
wholly-generated source candidates. The receipt-safe original vendor master
SHA-256 and 1,016 included/232 excluded counts match the archived policy.
Wholly-generated selection retained 2,394,936 source rows. All 350 file row
counts match the archived subset; 182 PO/revenue hashes match and 168
expenditure hashes differ. Neither FY2003 GL in the Windows Gold archive
matches the independent historical GL control digest required by the fused
runner. Preparation and the dashboard are under
session-run.tmp/assigned-corpus-rebuild. Full financial generation remains
pending verification of the historical controls and expenditure inputs.

**Owner-confirmed full-corpus target:** The 266,319,818-SJE assigned
historical-plus-generated Phase 2 corpus is the target. The separate
4,789,872-SJE generated addition is a bounded reporting validation only.
Its 14 parallel sorts finished. The attempted validation stopped because
the sort handoff compared Windows junction and physical paths by string.
The Scala handoff now checks physical file identity and was verified on
the actual FY2031 retained sort. The raw-VA report was stopped and its
partial output retained. The full assigned journals, ledgers, and dimensions
were not present in the inspected Windows run directories or Gold archives.
The accepted Intel Mac financial receipts identify the original producer.

**Owner direction, 2026-11-29:** Every new experiment in every phase uses
the declared synthetic corpus. Raw VA reporting was stopped at owner
request and the failed and stopped attempts are retained. The restart
uses the verified FY2031–FY2044 standalone synthetic monthly snapshot
(financial-direct-1, 2,394,936 balanced source pairs and 4,789,872 SJEs)
and the corresponding generation, vendor and assignment manifests.
The combined historical-plus-generated workload remains separate evidence.

**2026-11-29 expanded raw-VA report scope correction.** The active retry
uses the downloaded VA source, the small repository vendor master, and raw-VA
FY2003–FY2016 posting outputs. It did not consume the assigned/rekeyed
synthetic-reference or fused corpus. All three worker range cuts were
0000000000. Movement row allocation was 50 / 0 / 0 / 226,029,788.
The raw-VA output has a separate engineering scope and is ineligible as the
assigned-corpus reference for the five CCP configurations or AI evaluation.

**2026-11-29 yearly reporting sort handoff.** The expanded full-corpus
launcher has an opt-in reporting sort pool. A year starts its Scala reporting
sort after its posting commit, subject to shared job admission. Vendor
range selection waits for every yearly sort. The two-year FY2031/FY2032
verification released FY2032 first, observed it finish independently, then
combined both sorted partitions. All 23 reports match the accepted serial
reference exactly. The reporting suite passed 17 tests and the unchanged
FY03 smoke passed. The already-launched expanded retry uses the original
serial sort schedule. Full-corpus speedup remains unmeasured.

**Windows vendor master checkout:** Git now pins data/VendorMaster.csv to LF. The working copy SHA-256 matches the LF reference used by the running retry. External reporting dimensions should be supplied as LF copies with source and copy hashes recorded.

**Expanded reporting retry:** The first sort finished all 28 journal/ledger inputs and stopped on the vendor master byte-conservation check. Its 1,249 CRLF records were normalized to LF by the sorter. A fresh retry uses an LF copy with identical CSV content and records both file hashes. The prior attempt remains at G:/ledger-lab-runtime-data/windows-full-corpus-f252f3a-expanded. Retry logs are at G:/ledger-lab-runtime-data/windows-full-corpus-f252f3a-expanded-lf.

**2026-11-29 expanded full-corpus report started.** The four-worker
report uses the 14 committed monthly journal/ledger directories from c0d884c
and the f252f3a orchestration checkpoint. Its scope is the common 23-view
reference and aggregate DAG needed for the five retention comparisons.
The reporting sort started. Evidence is under
G:/ledger-lab-runtime-data/windows-full-corpus-f252f3a-expanded.
The five measured configurations remain separate from this common build.

**2026-11-29 first Windows full-corpus financial baseline and 5v recovery.**
FY2003–FY2016 monthly expenditure + PO at c0d884c completed financial prep
and posting in 52m17s from launch. All 28 SJE-balance and 14 ledger-balance
checks passed. The merged snapshot contains 226,029,838 SJE rows in 14
files (75.17 GiB); the partition catalog retains their checksums.
The separately timed 4 GiB 5v recovery consumed all 14 files and exactly
226,029,838 rows, with 0 short rows and 7,282,516 output rows across four
views. Scala elapsed time was 1,007 seconds, peak Windows working set
1,804,267,520 bytes. The [run summary](../../data/test_evidence/corpus_runs/run_20261129_173031/RUN_SUMMARY.md)
preserves coverage and timing caveats. The expanded 23-view report and AI
evaluation remain open.

**2026-11-29 APA reference compatibility fix.** Restored historical final-row precedence for duplicate APA reference labels in the Scala TTL. The source supplies agency names only. The checked-in reference order resolves Department of Veterans Services to 360. Vendor identity collision checks remain strict. All 14 APA tests and the unchanged FY03 smoke passed. A real FY03 January slice read 2,000 records and wrote 4,000 SJEs using the committed reference tables. This establishes compatibility with the prior loader rule; historical agency-key accuracy remains unverified. Evidence: session-run.tmp/full-corpus-apa-fix.

**2026-11-29 Windows full-corpus launch stopped at TTL.** Baseline f57f04e launched FY2003–FY2016 monthly expenditure + PO with four prep lanes, chain width two and seven admission slots. All four initial TTL jobs rejected an agency name shared by reference keys 160 and 360. No fiscal year completed. The mapping requires a source-backed resolution before retry. Logs: G:/ledger-lab-runtime-data/windows-full-corpus-f57f04e-run1/logs.

**Gold code location, 2026-11-29:** The owner moved the Gold code files from
Downloads to `G:\ledger-lab-gold-data`. Codex confirmed the directory exists.

**2026-11-29 engine-emitted aggregate evidence:** The shared Scala reporting
pass emits vendor-keyed nodes and links from signed relationship cells.
Serial and two-worker runs match all 23 views, input manifests and financial
controls (224 source pairs, 448 SJEs). The
FY2031/FY2032 monthly fixture preserves all 21 prior serial report files
byte-for-byte. All ten relationship cells match the emitted leaf amounts and
row counts. The reader navigates both parents and exports three evidence
encodings. The unchanged FY03 smoke passes. See the
[audit register](../../docs/VERIFICATION_AUDIT_REGISTER.md) and
[reader instructions](aim/Q2_PROCESS.md).


**2026-11-29 read-only horizon round passed (first measured trajectories):**
Owner approved the three-axis channel framing and five configurations. All 15
request batches (5 configurations x 3 epochs) match the 21 reference views and
exact financial controls. Cumulative seconds (build + 3 epochs, tiny fixture):
left wall 298, annual 364 (+66 build that served no required answer), monthly
IL 167, report catalog 110, GL wall 403. Measured failures: annual state
answered cheaply but failed exact monthly equivalence; GL/permutation state
could not feed the declared consumers at all (retained failed attempt).
Monthly IL overtakes the left wall during the second request epoch; the
catalog's read-only win awaits the append-only update round before any
right-side conclusion. Independent arrival = 21x the measured 99.3-second
request unit (arithmetic). An externally aborted first attempt is preserved.
[Audit outcome](../../docs/VERIFICATION_AUDIT_REGISTER.md); evidence:
`G:\ledger-lab-runtime-data\phase2-horizon-20261129-v2`. Development evidence
only: overhead-dominated absolute numbers, no updates, no replication, no
lifecycle pricing. Next: append-only update round; tonight's planned Windows
full-corpus run establishes a **new baseline** (owner 2026-11-29) rather than
reconstructing Intel Mac parity; Mac reruns later supply publication numbers.

**2026-11-29 four-state and graph rehearsals passed:** Owner approved the starting
retention/catalog and graph budgets. All four cold-build/request configurations
(source replay, annual, monthly, finite precomputed reports) match all 21 reference
views and 224-source/448-SJE controls. Physical caches are 0/8/8/21 files;
query input paths, hashes and released leases verify.
The bounded Scala graph producer/reader consumes 47 nodes/78 links; all three
encodings fit 32 KiB and exact exports/navigation pass. Ten tests and the
unchanged baseline pass after decimal-expansion/incremental-byte hardening.
Earlier test/budget/stdin failures are retained. [Audit](../../docs/VERIFICATION_AUDIT_REGISTER.md),
[graph usage](aim/Q2_PROCESS.md), [working Q2](Q2_DEVELOPMENT_2026-11-29.md).
Four-state evidence: `G:\ledger-lab-runtime-data\phase2-next-20261129-v2`;
final graph: `G:\ledger-lab-runtime-data\phase2-graph-budget-final-20261129`.
These are bounded Windows functional observations, not lifecycle pricing,
general cross-grain DAG support or trained-model results. Next: lifecycle
cadence/cache/update/measurement contracts and model/context budgets/fresh
investigation cases. Intel Mac publication repeats and Control handoff remain
later gates; full-corpus execution stays paused.

**2026-11-29 bounded annual recovery passed:** Existing annual movement history
fails exact monthly-answer equivalence, as expected. Fresh source replay through
the unchanged Scala monthly financial/report path recovers all 21 reference
views and exact 224-source/448-SJE controls; unchanged FY03 smoke passes.
Hashes, two reporting JVM resource receipts, joint-stage overlap and released
admission leases verify. [Audit](../../docs/VERIFICATION_AUDIT_REGISTER.md);
evidence: `G:\ledger-lab-runtime-data\phase2-annual-replay-20261129`.
This is one development batch, not lifecycle pricing or annual-journal-only
recovery. Next decision: the [proposed four-state/catalog and graph-budget
contracts](Q2_DEVELOPMENT_2026-11-29.md). No wall-profile enforcement, linked-DAG
prototype or new model training is claimed; full-corpus execution stays paused.

**Phase 2 opened, 2026-11-29:** Owner approved
[working Q2](Q2_DEVELOPMENT_2026-11-29.md) and directed documentation followed by
initial bounded tests. The opening covers four intended synthetic architecture
points, independent Control/engine/configuration comparisons, and memory-bounded
quantity-informed exploration of linked aggregates. Develop and prove tests on
this larger Windows machine, then repeat frozen experiments on the Intel Mac
for publication measurements. Initial preflight passed: 55 Scala tests,
admission/11 joint-gate Bash cases, unchanged FY03 smoke and real two-year
monthly/annual fixture validation (224 sources/448 SJEs each). All four
serial/two-worker joint validations passed; each same-granularity report
comparison matches 21 full-record views and input manifests. Independent
file/stream controls match; stage overlap, Windows JVM receipts and released
leases verify. The private driver's first admission-initialization failure is
retained separately. Evidence:
`G:\ledger-lab-runtime-data\phase2-initial-20261129-v2`; see the
[audit outcome](../../docs/VERIFICATION_AUDIT_REGISTER.md).
No four-point lifecycle curve or DAG-aware model is implemented by this opening.
Q2 remains revisable before the final same-requirements Control handoff.
The full-corpus flow remains paused; the first authorized step is bounded.
Next development gates are explicit wall/lifecycle contracts and annual
common-answer fallback, plus the bounded aggregate-DAG representation and fresh
exploration tests. No new learned model was trained by this preflight.

**Flow readiness, 2026-11-29 (bounded validation complete):** Shared CPU/free-memory admission
passes its Windows Bash failure/signal/resource tests. The unchanged FY03
financial fixture passes (1,520 SJE rows, 442 ledger rows, zero ledger amount
sum). A named two-year, 224-source Scala fixture passes monthly and annual
posting and exact materialized/streaming financial-control comparisons.
Both streaming sorts force two merge levels, conserve rows/UTF-8 bytes, retain
bounded final readers and omit final sorted files. The concurrent validation
coordinator passes 11 focused shell cases, including child failures, missing
markers, input/runtime mutation, configured-year coverage and empty classpath
entries. Final five-suite Scala regression passed 49 tests, including the corrected
UTF-8 record-byte limit. The frozen runtime passes all six real joint flows:
monthly/annual, each with serial reporting and 2/4 workers. Financial checks
and reporting overlap, both succeed, connected controls pass, and input,
runtime and driver hashes remain unchanged. Each worker report matches all 21
declared complete-record views and the exact serial input manifest. Report JVM
receipts number 2/8/12 per configuration, with populated CPU/working-set fields.
The unchanged FY03 baseline also passes on the frozen final runtime. See the
[compact evidence](../../data/test_evidence/flow_readiness_20261129/),
[audit register](../../docs/VERIFICATION_AUDIT_REGISTER.md) and
[measurement contract](../../docs/MEASUREMENT_AND_LOGGING.md) retain scope/limits.
Synthetic taxpayer receipts have an
[opt-in design contract](../../docs/PHASE_TWO_GENERATOR_CONTRACT_V1.md);
their financial adapter and party-kind consumers are not implemented.
No new full-corpus run or accepted lifecycle cost point. Execution is paused at
the owner's request; Q2 and formal Phase 2 entry are under discussion, not frozen
or authorized by these fixture results.

**Q2 development, 2026-11-29:** The owner identifies the latest discussion as
Paper 1's Phase 2 progression: separately configured CKB wall/IL points form a
cost curve at each requirements stage; the uninfluenced control contributes
an observed solution trajectory, not prescribed architectural alternatives.
Shared-output CKB belongs in the engine/configuration comparison. The
[reasoning and pre-execution checklist](Q2_DEVELOPMENT_2026-11-29.md) preserve
the design corrections, hypotheses and remaining measurement gates.
Windows implementation/evidence baseline: `b254650`. No lifecycle cost curve
or minimum is accepted. Next discussion: Paper 2 progression, starting from
the existing [Q2 exploration](aim/Q2_PROCESS.md), without silently changing its
scope or exposing CKB-side reasoning to the control.
The owner has since named the proposed Paper 2 model **QILM
(Quantity-Informed Language Model)** and identified accounting and
financial-market reporting as the intended contribution. A
[targeted xVal/TabDLM reading](Q2_DEVELOPMENT_2026-11-29.md#2026-11-29-031349-azt-utc-0700---qilm-and-the-closest-numerical-language-papers)
records substantial prior art, exact-amount and missingness cautions, and the
remaining novelty/evaluation questions. No conversational QILM is implemented;
the small learned branch-selection mechanism pilot below is now completed.
Owner correction: QILM's objective is learned financial relationships and
quantity-informed exploration, not merely inserting numbers into a shared
transformer or generating SQL. The current three-way encoding comparison is
prose, text-number financial tuples, and native tuples with an independent
typed quantity path; architecture remains open. See the
[Q2 correction record](Q2_DEVELOPMENT_2026-11-29.md).
The owner's REA/event-accumulation framing led to historical XIF research.
Archived Geneva 3.3 source exposes typed summaries linked to next-level detail
and address-based online drill-down. The
[XIF evidence note](Q2_DEVELOPMENT_2026-11-29.md) records this as a representation
lead, not current-runtime verification or a QILM implementation decision.

**2026-11-29 03:58:41 AZT (UTC-07:00) - Synthetic QILM mechanism pilot completed.**
Copilot executed the owner-approved Scala-fixture/local-Python-ML comparison.
Mean held-out next-branch accuracy across three seeds: prose 83.33%, text tuples
77.60%, native quantities 99.22%. Native disablement/misalignment scored
22.66%/14.84%; trained misalignment control 34.11%. Predeclared thresholds,
eight focused tests, 224 Scala controls, independent scoring of 2,304 predictions
and exact ordinary-score replay pass. See the
[evidence and limitations](../../data/test_evidence/qilm_exploration_20261129/README.md)
and [Q2 process](aim/Q2_PROCESS.md). This is a frozen small language encoder
with trained selectors, not conversational QILM, full LLM fine-tuning,
real-world/market reporting, a resident GenevaERS implementation or a cost point.

**Windows measurement correction, 2026-11-29:** Owner requires complete
process metrics. The annual attempt is functional evidence, not the
measured comparison: the Windows runner leaves CPU and peak RSS blank when
`/usr/bin/time` is unavailable. JVM committed heap is not peak RSS. An opt-in
Scala-process measurement boundary now captures Windows OS peak working set and
user/system CPU for opt-in direct financial JVMs, including `21s`. The FY03
fixture passed with five populated process rows; a missing JNA dependency
failed before the target ran, and the default unmeasured fixture still passed.
An independent live Windows process observation was below the same PID's final
reported peak working set and CPU, as expected. The wrapper's CPU counters
also passed a JVM process-CPU comparison test. These are preliminary checks,
not instrumentation-overhead or end-to-end coverage evidence.
The exploratory annual financial controls and three-worker reporting passed.
A separate measured FY31 three-worker reporting preflight passed connected
checks with all 11 JVM process receipts present. Controls, orchestration, cross-process memory,
measurement overhead and full reporting coverage remain to be established;
monthly and annual must be rerun under the same measured configuration.
The measured pair started at 01:34 AZT, monthly first and annual only after
the monthly financial controls and reporting pass. Twelve monthly prep JVMs
were observed live, and initial TTL CPU and peak-working-set receipts were
present. A terminal dashboard is open. The paired driver freezes and hashes
its runtime jars, requires process receipts and controls, and stops on failure.
Neither run is accepted until completed and the remaining overhead and
orchestration evidence is resolved.
The owner identified the serial posting width as inappropriate for the desired
parallel configuration and selected 12 posting lanes. The first measured monthly
attempt exited before the stop request could take effect: its FY36 chain returned
127 without a diagnostic in its retained chain log. That failed attempt is not a
cost point. A fresh monthly-then-annual measured pair launched at 01:41 AZT with
12 prep and 12 posting lanes, retaining the prior attempt. Its terminal dashboard
shows the new roots. Nine fiscal-year partitions' monthly post steps started at
01:43:41-01:43:43 before any of those steps logged completion; parallel posting
is therefore observed. Final controls and reporting remain pending.
The monthly financial run subsequently completed with exit 0. Its launcher
then stopped at the metrics gate because that gate compared quoted CSV fields
as unquoted text. A corrected validator checked the seven expected measured
process rows for every year and the view process; all passed. Runtime hashes
also passed. A separate recovery driver resumed the measured financial control
without rerunning financial processing and will run reporting and then annual
only after their gates pass. The original failure and recovery are retained.
The recovered monthly financial control and three-worker reporting completed:
1,986,820 report reconciliations, 20 synthetic validations, and 160,032
conservation checks passed. The annual 12/12 financial run also exited 0;
its measured financial control started at 02:10 AZT and reporting remains
gated behind that control. The dashboard automatically switches from monthly
to annual when the annual root appears, so the annual report shows not started
until the control passes. Both runs have since completed: each financial
control passed 2,394,936 source pairs and 4,789,872 SJEs; annual reporting
passed 280,042 reconciliations, 20 synthetic validations, and 160,032
conservation checks. Both reporting class hash checks and frozen financial
runtime checks passed. Corpus financial wall time was 339 seconds monthly
and 302 seconds annual; measured financial controls took 497 and 484 seconds.
The sums of the separately timed reporting stages were 480 and 209 seconds,
respectively, counting each concurrent worker wave once. The monthly run's
original metrics-gate failure is retained, followed by corrected validation
and a separate recovery. Both archive attempts warned that optional Python
totals were unavailable. These are exploratory observations, not accepted
cost points: orchestration/measurement overhead and replay/query costs remain
unmeasured, the two runs are unreplicated, and the independent prep/post limits
can oversubscribe. Annual ledger output does not retain monthly answers.

**Annual synthetic configuration, 2026-11-29:** Owner selected the annual
ledger variation. Use the same published synthetic inputs, FY31-FY44, 12 prep
lanes, one posting lane and direct Scala launch as the Windows monthly run.
This tests annual versus monthly output capability on this synthetic workload,
not the unavailable Intel input or a complete lifecycle cost curve. Annual
ledger data do not retain monthly answers; any replay needed to recover them
must be measured separately.

Verification claim: annual SJE and ledger periods produced by the existing
two-digit-year launcher are consumable by expanded reporting. The FY31 pilot
completed, but falsified that claim: EXP, REV and PO SJEs and ledger records
have period `31`, while expanded reporting requires four-digit fiscal periods.
The existing Phase Two financial checker also assumes monthly source periods.
The pilot is retained at
`G:\ledger-lab-runtime-data\phase2-windows-synthetic-20261128-restart\annual-pilot-1`.
Correct the annual record contract and verification before full annual reporting;
do not call the pilot a cost point. Windows process-level CPU and peak RSS are
still unavailable in the runner, so a first full run is exploratory.
Annual APA and PO output now normalize abbreviated fiscal years to four digits;
the financial checker explicitly supports annual periods while preserving its
monthly default. Three focused tests passed. A fixed FY31 annual run produced
342,242 journal and 20,003 ledger rows; every journal period was `2031`.
Expanded reporting consumed that year and passed 20,003 reconciliations,
20 synthetic validations and 160,032 conservation rows. The unchanged FY03
fixture passed (1,520 journal rows, 442 ledger rows, zero sum); a separate
FY31 monthly rerun matched the earlier monthly journal, ledger, GL and
permutation-table hashes. The earlier monthly engine jar was frozen and hashed
before rebuilding.
The 14-year annual workflow launched at 01:10 AZT in the separate
`G:\ledger-lab-runtime-data\phase2-windows-synthetic-20261128-restart\annual-direct-1`
attempt; multiple Scala prep JVMs were observed live. Its financial controls
passed 2,394,936 source pairs and 4,789,872 SJEs. Three-worker reporting
completed, including 280,042 reconciliation rows, 20 synthetic validations and
160,032 conservation rows. Sort, extract wave, reduction wave, combination and
checks took 78, 153, 1, 10 and 3 seconds, respectively; the measured FY31
preflight ran concurrently, so these timings are not isolated. The optional
Python archive totals failed. This remains an unmeasured exploratory run; the
monthly engine jar and output are retained.

**Windows direct financial completion and reporting preparation, 2026-11-28:**
The direct attempt completed all 14 years of `ttl,2p,2m,3,20,21` and
legacy `5v` with exit 0 in 541 wall seconds, excluding source generation.
The optional archive Python totals step failed because Python was unavailable.
Independent Scala financial controls are still running; expanded reporting and
acceptance remain pending. A queued serial report was stopped before launch
after the owner recalled the accepted three-worker Mac configuration. Its
three-range source was recovered from the supplied Q2 archive as the isolated
`reporting-source-9bc12a3` snapshot; it is not the current repository build.
The archived driver requires an existing parent input manifest, which this
new population does not have. The Windows population is not input-equivalent
to the accepted Intel workload; no cost comparison is claimed.

**Planned three-range reporting contract:** This is the existing aggregation-only
reporting workload, not a new SJE engine. Scala reporting-sort materializes
the 28 committed journal and ledger files in vendor/full-dimension order.
The proposed parent-manifest preparation will identify those files from the
sort receipt and scan the declared vendor, assignment, reference and synthetic
history files using the existing CSV input contract; the existing Scala range
preparer must independently verify full row counts and hashes. Three bounded
workers consume disjoint vendor ranges, followed by the existing combiner and
connected-view checks. A focused serial-versus-three-worker fixture must verify
the new manifest contract before the full report. Sort, manifest preparation,
range preparation, workers, combination and checks are separate physical
stages; output is analytical, not canonical financial state. Source lineage,
effective dates and reconciliation remain subject to the existing Scala controls.
Per-process Windows RSS and CPU are not supplied by the existing financial
runner, so the existing timings alone do not satisfy cost evidence gates.
The financial control subsequently passed: 2,394,936 balanced source pairs
with lineage, date and rule identity, and 4,789,872 SJE rows. The isolated
recovered build compiled on Windows; the focused three-range fixture passed,
including exact equality between the serial parent manifest and the new
preparer, range hashes, combined views and connected checks. An initial fixture
attempt failed because the archived snapshot lacked its temporary parent
directory; it passed after creating that directory.
The full three-worker workflow started in the separate
`G:\ledger-lab-runtime-data\phase2-windows-synthetic-20261128-restart\reporting-three-way-1`
attempt; the Scala reporting sort was observed processing FY31. It uses the
accepted Mac range cuts `v,v5`, three 2-GiB workers with one active processor
each, and distinct sort, manifest, range, extract, reduce, combine and check
stages. Its dashboard is in a separate terminal.
The reporting sort was one sequential JVM and completed in 86 seconds; the
parent manifest and range preparation then completed. Three extraction workers
started together. Worker 0 completed extraction, while workers 1 and 2 were
observed actively using CPU. Sequential sort is a limitation of this attempt,
not evidence that the worker stage is serial.
The workflow subsequently completed with exit 0. Manifest preparation took
1 second, range preparation 6 seconds, parallel extraction 307 seconds,
parallel reduction 1 second, combination 32 seconds and connected checks
9 seconds. Extract workers read 1,024,364, 2,890,769 and 2,876,559 records.
The combined report passed 1,986,820 reconciliation rows, 20 synthetic
validations and 160,032 conservation rows; its 6,776,692 financial inputs
cover 5,001 vendors. The input manifest matched the combined manifest and
compiled class hashes remained unchanged. This is a standalone synthetic
functional run, not full-record or precision-equivalence evidence against the
unavailable Mac baseline; Windows per-process RSS and CPU are not captured.

**Windows FY2014 diagnostic, 2026-11-28:** Owner approved a one-year monthly
expenditure-plus-PO functional pilot while the corpus download continues. All 12
expenditure files and the PO file independently matched the catalog hashes; the
receipt and reference hashes are under `G:\ledger-lab-runtime-data\pilots\windows-fy2014-20261128`.
The current vendor master differs from the retained expanded Intel preflight
hash. The pilot stopped in TTL before reading transactions because the real
agency reference maps "Department of Veterans Services" to keys 160 and 360.
Posting and views did not run. The download continues; this failed attempt is
not a timing comparison, full-corpus run, or cost-curve point. Logs and receipts
are retained in the pilot directory; the automatic repository archive stopped
after copying the failed wall-clock record. A synthetic reference scenario has
an existing generator, but would change the workload and requires a separate
decision. Owner subsequently requested holding the pilot and considering a full
synthetic Phase 2 test instead. Owner now authorizes one Windows baseline run
after download completion, subject to input identity, platform and admission
checks; variations follow separately. The download completed with 383 verified
files and two placeholders. The supplied Q2 development archive has reports,
controls and source, but not the large runtime corpus. Prepared historical inputs,
the v6 generated inputs, wholly-generated subset and retained Phase 1 controls
are absent here. Windows tests also expose sort byte-conservation failures and
other platform failures; the Phase 2 launcher includes macOS-only assumptions.
No Phase 2 execution has been admitted or started. See the
[audit register](../../docs/VERIFICATION_AUDIT_REGISTER.md).

**Windows synthetic preparation, 2026-11-28:** Owner requests proceeding without
the unavailable old runtime packages and deferring result validation until after
the run. Prepare a new standalone synthetic population using the existing
10,000-component, SY01-SY14 recipe and annual calibration, without the unavailable
reused-activity selection. This is not the accepted historical-plus-generated
population and cannot be treated as an identical baseline. Source generation
is separate from financial processing; required platform and fail-stop gates
remain in force before launching the financial path. The JVM's LF separator is
explicitly configured for the declared LF internal-sort contract on Windows.
Generation launched at 19:23 AZT in the isolated external root
`G:\ledger-lab-runtime-data\phase2-windows-synthetic-20261128`; its JVM was
observed consuming CPU. At owner direction it was stopped before completion;
the unpublished partial attempt is retained. The planned 12-lane financial
launch was never started or queued. No financial processing ran.

**Windows synthetic restart, 2026-11-28:** Owner requested restarting and opening
a terminal dashboard. A fresh standalone generation ran at
`G:\ledger-lab-runtime-data\phase2-windows-synthetic-20261128-restart`; the
earlier partial attempt remains untouched. A Bash handoff checked the successful
generation receipt, published inputs, free disk and memory, then started the
existing Scala pipeline for monthly `ttl,2p,2m,3,20,21` and scheduled legacy
`5v`. The requested 12 prep lanes are not a strict 12-process cap: one
posting worker can overlap, and views can overlap posting after preparation.
The terminal dashboard displays generation, handoff and worker logs. The
generation completed and published its inputs, and financial prep started at
19:53 AZT; FY36 TTL and PO completed successfully. The dashboard now groups
each year's step timings and row counts under SJE generation and posting.
FY37 prep subsequently failed after six sbt boot-socket collision attempts;
six prep years finished and seven failed with the same boot-socket error; FY44
did not start, and posting and views did not run. The failed attempt and its
partial evidence remain separate.

**Windows compiled-process restart, 2026-11-28:** A new attempt at
`G:\ledger-lab-runtime-data\phase2-windows-synthetic-20261128-restart\financial-direct-1`
uses the published synthetic inputs and runs the same compiled Scala LedgerApp
directly instead of launching sbt for every step. The unchanged baseline
fixture passed with 1,520 journal rows, 442 ledger rows and zero ledger sum; a
direct posting/GL/permutation/summary fixture also passed. A fail-marker probe
confirmed that a queued preparation worker does not start after a failure.
Twelve prep workers were observed starting at 20:08 AZT, and eleven TTL steps
had returned success by 20:09; completion is pending. The classpath and hashes
of its jars and launch scripts are retained with the new attempt. Direct-JVM
timings exclude sbt startup and are not comparable to the prior sbt attempt.
Expanded Phase 2 reporting and validation are not queued. This new synthetic
population is not the matched Intel baseline.

**Windows fixture preflight, 2026-11-28:** On Windows Git Bash with JDK 21 and sbt 1.10.11,
the checked-in FY03 fixture passed: Step 2 read 759 rows and wrote 1,520 journal rows; Step 3
read 1,520 and wrote 442 ledger rows; ledger amount sum 0.00. The machine lacks native symlink
privilege, and the generation commit passed using a directory junction. This is fixture-only
platform evidence, not full-corpus readiness; no full engine run was launched.

**Owner-directed Windows/Intel comparison plan, 2026-11-28:** After the external corpus
download finishes and its manifest is hash-verified, prepare one Windows full-corpus run against
the retained Intel Mac runs `20261111_014229` and `20261111_064052`. Those runs covered
FY2003-FY2016 monthly expenditure and PO processing, with four prep lanes, chain width two and
early `5v`; the later run took 8,544 wall seconds. The recorded host is Intel Mac, four CPUs and
16 GB RAM. See the [baseline record](../../docs/COMPANION_BASELINE_RECORD_2026-11-12.md) and
[run-4 wall-clock evidence](../../data/test_evidence/corpus_runs/run_20261111_064052/corpus_wallclock.csv).

Before interpreting a Windows timing, reconstruct the legacy launch/input settings and verify
which can be held constant. The historical manifest leaves Java version and several workload,
rule and input identity hashes blank; the Windows source revision may also differ. Treat one
Windows run against the two Intel results as exploratory context, not a replicated cross-host
CCP point or a speedup claim. The Mac ARM records
([first](../../data/test_evidence/corpus_runs/run_20261113_141215/RUN_SUMMARY.md),
[second](../../data/test_evidence/corpus_runs/run_20261113_141607/RUN_SUMMARY.md),
[third](../../data/test_evidence/corpus_runs/run_20261113_141827/RUN_SUMMARY.md)) are fixture
rehearsals and are not the comparator. This remains a plan, not launch admission; reconcile the
workload with current selection and pass the applicable gates first.

**2026-11-18 reflection added:** Owner requested an account of what Codex failed
to apply automatically and learned through the work, rather than an execution
chronology. The individually timestamped entry in
[CODEX_REFLECTIONS.md](CODEX_REFLECTIONS.md) addresses the recurring gap between
describing and applying CKB, record liveness/spill distinctions, vendor work skew,
decimal context, completion estimates and the allocation/AIM feedback objective.
It distinguishes conversation-level learning from unknown training causes and
adds no implementation/evidence upgrade. CKB-side journal only; no Control
disclosure. Runtime facts are linked to accepted receipts.

**ARM development transfer, 2026-11-17:** Owner explicitly approved the55MiB
package and personal OneDrive destination after automatic review initially
rejected the unapproved egress. Six accepted baseline report CSVs, controls and
source9bc12a3 are now copied with matching SHA256 to
`OneDrive-Personal/LedgerLabOutputs-Q2-Development/phase2_20261117_v1`.
File Provider confirms uploaded1/errornil for archive, checksum and README.
ARM download is not independently checked. Evidence:
`data/test_evidence/q2_arm_development_20261117_v1/`. No model run or publication.
The later three-worker run also passed all21 full-record comparisons and is
accepted with its documented precision correction; completion committed61c7605.

**2026-11-17 15:36:37 AZT (UTC−07:00) — Three-worker reporting accepted with documented precision correction.** Codex automated gate: all21 full-record comparisons, original inputs/classes, controls and seven census profiles pass. Worker wave80m37s; preparation740.76s; combination358.55s; report-only correction161.66s. Original failed census and303-share defect preserved. Accepted evidence: data/test_evidence/reporting_three_way_20261117/completion/ACCEPTANCE.md. This is an observational multi-factor engineering comparison; fixed-context future runtime is unmeasured. Allocation/basis feedback remains planned; upload deferred.

**2026-11-17 corrected census passed; final audit continues:** All seven census
profiles now exactly match baseline after the verified303-share correction.
Original relationships and initial census/FAILED marker are retained separately.
Financial/synthetic controls and strict movement/balance/relationships/reconciliation/
activity/AIM/cross-vendor proofs pass. Large temporal/master record comparisons
remain active in session3725/JVM10725; reserve monitor10084 enforces40GiB.
Finalizer session18200 waits for all18 remaining-selection proofs, then rechecks
all21 unique outputs, reference hashes, frozen classes, inputs, controls and census.
Only then it writes completion evidence/timings and locally commits its own clean
status pages and evidence. Script `scripts/finalize_three_way_reporting_evidence.sh`
is committed as `dbd70ac`; pending-proof rejection was tested. No full acceptance
or timing ratio yet. Isolated fix `9bc12a3` passes20 tests. Dashboard1786 shows
the active verification stage. Next planned slice is allocation/basis feedback;
upload/publication and Q2 models remain deferred.

**2026-11-17 completed worker run; acceptance held for precision:** All three
workers and final combination finished. Worker-wave wall4837s; combination358.55s;
preparation740.76s. Independent reporting controls pass:19943155 reconciliation,
3163680 conservation,20 reference cases,286277734 financial rows/98865 vendors.
Census gate failed only on relationships:4756111 rows in both, baseline731834020B
versus candidate731832242B; maximum record278 versus273. Other six census rows
are identical. Root FAILED rc1 is preserved; this is not an accepted completed run.
First strict mismatch is a derived share's precision, not amounts/counts in the
selected vendor. Baseline spill/reparse expands BigDecimal MathContext; direct
CKB delivery retained34 digits. Isolated precision branch prepares an invariant
delivery fix and two-reader bounded Scala report-only correction. First affected
vendor's candidate matches baseline exactly; original report remains unchanged.
Full candidate correction,20 other full-record output comparisons and regression
tests are running. No timing ratio or full equivalence acceptance yet. Upload
remains deferred; no Q2 model work.

**Three reporting workers live, 2026-11-17 12:56 AZT:** Preparation completed
successfully in740.76s. Concurrent JVMs84355/84356/84357 in driver group80675
are extracting workers0/1/2; all three have live CPU activity. Verified financial
range counts are154341930,72524043,59411761 respectively, totaling286277734.
Selected byte intervals total102677954310 bytes (ledger headers excluded), with
full-file and interval hashes retained in `vendor_ranges.csv`. Worker0 is the
unattributed range; other workers process attributed vendors concurrently.
Compressed report outputs are appearing; final global collapse, full controls,
census and exact21-output comparison remain pending. Dashboard window1532
selects the new root. No completed timing or performance ratio is claimed yet.

**Final-collapse wiring verified:** Owner explicitly confirms final cross-worker
sort/collapse work. Frozen `e788d67` already invokes ReportingPartitionCombine
after all three worker reductions. Cross-vendor totals use6 key fields, temporal
summary13, attribute summary10, with all remaining measures reduced by existing
ReportingSums (10000-key/32MiB bound, fan-in16). Vendor-local outputs concatenate
in range order; no intermediate concatenated summary file is written. All18
fixture tests passed, including complete serial/combined record comparison and
independent controls. Full-run preparation has verified journals through FY41;
three-worker execution/final collapse are still pending, not accepted by narrative.

**2026-11-17 owner-requested three-way replacement:** Single-worker driver68582
and JVM68667 intentionally terminated after43min; outputs and
`STOPPED_BY_OWNER_REPARTITION` retained. Its queued audit69309 was cancelled.
Compilation/test activity during its final preparation period also prevents
treating it as a clean completed comparator. No prior financial inputs or
retained results were deleted. Frozen isolated branch `phase2-reporting-three-way`
commit `e788d67` passes all18 ReportingPassSpec tests, including named
three_range_equivalence, empty ranges, source ordinals, gzip intermediates,
global additive summaries and corrupted range-hash rejection. Independent audit
tool falsifiers also pass. Evidence lives in that branch's
`data/test_evidence/reporting_three_way_v1/`.

Replacement session69014/driver80675 starts verified range preparation at12:43 AZT
in `session-run.tmp/phase2_reporting_three_way_v1`; three workers launch after
preparation, each2GiB/1 active processor, ranges before`v`, `v` to`v5`, and`v5`
onward. Accepted financial/sorted inputs are reused. Preparation scans source
bytes once for original ordinals/row counts/full and interval hashes, separately
timed. Each worker then seeks its disjoint intervals. Large worker-only views
are compressed; assembled public reports remain ordinary CSV. Preparation,
individual JVMs, worker-wave wall time, combination, checks/census and exact
21-output audit are recorded separately. This differs from the serial resource/
materialization profile and is an engineering turnaround comparison. Disk
admission149527024KiB free versus148377418KiB conservative requirement, retaining
40GiB reserve monitoring. Full corpus equivalence and timings remain pending.

**Parallelism check, 2026-11-17 12:14 AZT:** Owner correctly observes no
parallel reporting workers. Live JVM68667 uses ActiveProcessorCount=1; source
ReportingPass has a serial priority-queue merge/dispatch loop. This matched
baseline profile was an implementation choice, not a CKB requirement. Raising
the processor flag alone cannot parallelize the loop. Future worker partitioning
must address the dominant zero-vendor group and explicitly merge vendor features,
contributor counts and global summaries; whole-vendor sharding alone leaves skew.
Current frozen timing run continues unchanged. Observed read positions12.7GB;
these are buffered read positions, not completed-row acceptance or an ETA.

**2026-11-17 improved reporting running:** Prior results commit `cd242fc` is
pushed to origin/main. Owner-approved 13-output lossless archival and six journal
alias removals completed, with decoded SHA verification and receipts retained in
`data/test_evidence/phase2_derived_baseline_20261116/baseline_archival/`.
Full matched CKB reporting rerun started 18:56Z, session62327/process68582,
root `session-run.tmp/phase2_reporting_ckb_v1`, isolated frozen commit `224a7c0`.
Same28 sorted inputs, 2GiB heap/one active processor; about145GiB free at
admission, 40GiB reserve. Dashboard Terminal window1532 selects the new run.
All17 focused tests and separate500064-row controls passed before launch.
Actual output equivalence, full controls and paired timings remain pending.
Separate post-engine full-record audit is queued in session13773; it will compile/run
outside the frozen timed build after workflow completion, compare21 outputs and
write `COMPARISON.md` with scoped paired timings. Audit tool tests have not yet
run; their execution is part of that post-engine queue. Lightweight observer53959
retains correctly decoded decimal/hex file offsets without an ETA. Upload helper and payload manifest prepared;
no upload/publication or Q2 models. This supersedes the pilot-only/no-improved-
implementation descriptions below.

**2026-11-17 baseline accepted:** Session84820 exited0 after extraction, reduction,
independent checks and census. Exact28 input/count/hash and side-input/class
verification pass; four selected identity/date cases pass completed-generation
review. See [accepted results](../../data/test_evidence/phase2_derived_baseline_20261116/full_reporting/ACCEPTANCE.md)
and [study conclusion](../../data/test_evidence/ckb_reporting_transfer_20261117/CONCLUSION.md).
Dashboard97164 remains available. Observers/producers completed normally. Owner
requests prior results committed/pushed first, then uploader and improved rerun.
No publication, Q2 models or improved implementation yet. Exact13-file verified
archival now approved for space; only pilot copy exists, original retained.

Receipt verifier `scripts/verify_phase2_report_receipts.sh` is prepared for
after-completion use: exact28 producer/sort/extract rows+hashes, actual source/
sorted sizes, side-input hashes, Scala verdict-scan receipts and frozen classes.
Metadata fixtures pass and missing partition/hash/side-input mutation/incomplete
attempt are rejected. The actual completed-run receipt verification now passes;
no financial logic changed.
Evidence: baseline receipt_verifier/. Semantic review and session exit remain
separate gates.

Study protocol now records actual metric scopes: accumulator merge-level sums
across vendors are not full-corpus pass counts; spill-byte fields are stage-local
logical writes, not disk traffic or retained footprint. Source inspection only;
terminal counters and final acceptance remain pending.

Source trace also shows presorted full keys equal ordinary bucket grain. The
layer plan now prioritizes a current-full-key fold candidate, with split-file
fixture, encoded/literal ordering and once-per-vendor contributor checks. No
live implementation or measured saving is claimed.

Study access_provenance receipt preserves exact d9dbd2d launch-tree CKB model,
gates and agent rules with blob IDs/SHA hashes. Generated-record delivery groups
were documented there before launch; this proves availability at launch, not
per-turn reading, comprehension or hidden-training causation.

Early reassigned target v777305... now emits SIM_I000030,449,292 mixed financial
input rows and reporting identity_rekeyedfalse. Actual assignment/master and a
private-key-excluded normalization projection agree on reassigned_activity from
the original zero vendor. Receipt early_report_review/reassigned_*.csv; completed
generation/date views/wholly target/full controls still pending. No acceptance
or maturity upgrade.

Study environment receipt captured mid-run at14:47:00Z: macOS12.7.6,
Temurin21.0.8+9,16GiB host RAM,2 physical/4 logical CPUs. Current reporting is
still configured1 active processor/2GiB heap. Exact launch build.sbt and SHA
receipt retained. Do not backdate this observation or infer launch thermal/cache
conditions. No live configuration change.

**2026-11-17 measured transfer study designated mid-run:** Owner requests current
and concluding evidence plus a formally compared improved rerun. See
[CKB reporting transfer study](../../docs/REPORTING_CKB_TRANSFER_STUDY.md), ID
CKB-REPORT-TRANSFER-20261117. Initial evidence snapshot is hash-verified; observer
18501 captures terminal logs/metrics/status without changing the financial job.
Observed implementation transfer failure is distinct from the unproven training
cause. Mid-run registration, missing counters and confounding are explicit.
Owner confirms building agents had complete CKB access throughout: restrictions
on access alone cannot explain this case. Effective retrieval/application and
the specific cause remain unresolved; see the study's exposure distinction.
This supersedes prior nonmeasurement intent; no paper cost point or final
acceptance is claimed. Section9 remains the proposed improved architecture.

**2026-11-17 reporting redesign planned:** Owner requests a better CKB model and
an engineering rerun after learning from current reporting. Section9 of the
[layer plan](../../docs/STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md)
now prioritizes partition/producer identifiers, generated analytical records
feeding dependent views, shared summary keys, direct merge/reduce exits and a
measured comparison of spill policies. It specifies baseline equivalence,
bounded-state dependency fixtures and subset/full-corpus reruns. Design_only;
no live job or financial classes changed, no performance improvement established.
Owner clarified spill lifetimes: view-owned cross-vendor outputs finish after
corpus input; oversized vendor SJEs stream and expire after consumption while
reusable effective-dated party/contract targets remain resident. Section9 now
separates these from summary-map pressure and specifies an oversized-vendor
bounded-memory falsifier. This remains a proposed contract.

**2026-11-17 next-phase assessment:** Owner directs the current reporting run
to continue unchanged. Financial14-year controls passed; reporting acceptance
remains pending. All28 report sorts completed and match accepted producer
row/path/size metadata (286,277,734 rows). Extraction JVM82547/session84820 and
dashboard97164 confirmed live at2026-11-17T12:57:55Z. Input reads and report
partial outputs advanced across observations. A read-only thread sample identified
synthetic dated-view generation in finishVendor; these are activity diagnostics, not
completed-row counts. Actual reporting storage
admission passed with40GiB reserve intact; receipt `full_report_sort` retained.
The [stream and allocation feedback plan](../../docs/STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md)
is design_only: reuse unchanged core inputs, apply prior committed receiver
weights, regenerate basis alongside perspectives, quantify allocation impact,
and verify the final rules with the new basis. Approximate three-hour downstream
cycles are a planning assumption. A stable denominator total alone is insufficient
when receiver weights change. No new engine or Q2 model executed. Owner-approved
89-file inactive-attempt archival completed with decode/SHA verification;
receipt: `session-run.tmp/inactive_phase2_archive_v1/ARCHIVE_COMPLETE`.

Updated 2026-11-16 (Arizona). Latest bounded financial-lineage checkpoint:
**`5e44a8e`** (lineage-v2, pushed). Initial Track D consolidation: `ddde891`; broader collaborator review and path reorganization follow here;
those infrastructure commits made no engine changes or financial executions.
Subsequent bounded work is recorded below; no paper edits or new Control read.

## Workstreams and reading path

Owner direction, 2026-11-15: Track D is the main research path. Former B1/B2 now
sit inside it as [CCP cost/capability](ccp/STATUS.md) and
[AIM / financial exploration](aim/STATUS.md). The Control is the separately
implemented comparison system; its comparison is one component of Track D.
Redundant `D-control` and B1/B2 pointer paths are retired; research IDs CCP/AIM
and evidence paths stay unchanged.

Track A's external insurer material is intended for the paper's conclusion;
its results are not local evidence until supplied and qualified. Track C/Berka
is retained as an exploratory footnote candidate, outside the active work path;
its source-lineage limits and failed locked protocol remain explicit. No footnote
or conclusion is written by this reorganization.

For a new collaborator, follow the
[fresh-checkout path in the contributor guide](../../CONTRIBUTOR_ONBOARDING.md#first-visit-from-a-fresh-checkout).
Returning contributors can skip the overview. The
[old project brief](../../docs/archive/PROJECT_BRIEF_PRE_READABILITY_2026-11-15.md) is archived directly; the overview supplies current orientation. The [contributor guide](../../CONTRIBUTOR_ONBOARDING.md) explains the architecture's
rationale and routes implementation work to its contracts. Read history when a
specific decision needs explanation; do not reconstruct the current plan from it.

Superseded plans and the pre-measurement Track D notes now live in the
[retired-plans archive](../../docs/archive/retired_plans_2026-11-15/README.md).
Redundant pointer files have been removed; current links go directly to retained
documents. The archive keeps their reasoning and unfinished ideas without making
those old assignments part of the active reading path. No runtime evidence changes.

**2026-11-15 reflection on the transition:** [From establishing the laboratory to carrying an experiment forward](CODEX_REFLECTIONS.md#2026-11-15-091542-azt-utc0700--from-establishing-the-laboratory-to-carrying-an-experiment-forward)
considers the end of startup and approaching Phase 1 conclusion, with CCP/AIM as
parts of one inquiry. Qualitative interpretation, not formal phase closure or new
evidence. The journal moved intact from `D-control` to `D-experiment` at `9cab0c0`;
`484925d` removed only the old-path pointer. Timestamp requirements are now explicit
in AGENTS and the contributor guide. Runtime checkpoints and next gates are unchanged.

## Current plans and evidence

**Owner requested restart:** Metadata repair applied;46 metadata/reporting tests
and28 remaining baseline/control tests pass (74 across12 suites). Financial
class checksum verification excluding only dimensions passes. All14 years and
global controls accepted266,319,818 journal rows. Preparing fresh reporting root
from those completed partitions; no reposting. Original metadata failure remains
preserved. Archive rejection still applies; no old attempt files changed.

**Owner paused; full financial controls passed, metadata failure diagnosed:**
All14 year controls and shared full-population controls passed (266,319,818
journal rows). Original driver exit1 occurred afterward at the known fund header
mismatch in dimensions. Production metadata patch is applied, uncommitted;
46 tests/6 suites passed in `session-run.tmp/fused_metadata_schema_fix_v1/production_tests.txt`.
No financial/test JVM remains running at the diagnostic check. Reporting has not
restarted. Automatic review rejected archival of89 preserved files because
removal of their uncompressed originals lacked explicit authorization; none ran.
Do not resume execution without owner resumption. Prior live/unapplied entries
below are historical checkpoints.

**Wave3 passed; twelve of14 accepted:** FY03–FY14 each completed exact native/
combined GL and observer row controls. Final wave FY15/FY16 is active on verified
JVMs58296/58297, same group42994/session11522. Gate:210,080,804KiB free,
90,225,074KiB worker reservation plus40GiB reserve; class hashes reverified.
Global all-year controls follow these two. Keep production metadata patch
unapplied until then; reporting/validation/Zenodo script still pending.

**Reporting storage planning inventory only:** Preserved failed/stopped serial
v1/v2 and fused admissionv1/v2 occupy about38GiB before any compression. Snapshot
in `data/test_evidence/phase2_derived_baseline_20261116/stopped_attempt_storage.txt`.
No compression/removal occurred; raw/wholly/v6 inputs, retained reports, active
run and successful admission are excluded. Use actual reporting admission gates;
allocation alone does not prove reclaimable space. FY11/12/13 now posting after
native gates; FY14 still sorting. Final controls remain pending for this wave.

**Wave2 passed; eight of14 accepted:** FY03–FY10 each published financial
completion after exact native/combined GL and observer row controls. Wave3
FY11/12/13/14 now has four verified live JVMs52343–52346, group42994/session11522.
Admission:252,423,628KiB free,184,607,438KiB worker reservation plus40GiB reserve;
frozen-class check passed again. FY15/16 remain queued. Metadata patch still
isolated/unapplied; full all-year controls and reporting/results acceptance pending.

**FY09 accepted; five of14 financial years passed:** Native GL hash matched the
retained reference exactly, declared missing-PO placeholder produced0/0 accepted
rows, and all17,012,068 combined journal rows reached GL/permutation during one
posting read. Ledger1,010,562; exact GL keys356,272. FY07/08/10 still posting in
session11522/group42994. Continuation class guards now verified on macOS with
both metadata-only allowance and financial-change rejection. Production metadata
patch remains unapplied; full financial/report acceptance still pending.

**Reporting continuation prepared, not run:** New Bash-only
`scripts/run_phase2_fused_reporting.sh` links all accepted financial partitions
into a fresh reporting generation after metadata repair, preserving original
attempts. Syntax and fail-closed admission tests pass: incomplete full run and
completed two-year fixture both rejected before output creation. Actual workflow
execution remains pending after all14 financial controls and production repair.

**Actual first-wave metadata preflight passed:** Isolated repaired class completed
exit0 on actual historical/v6 master/assignment/reference snapshots plus FY31–34
actor candidates, publishing separate DIMENSIONS_COMPLETE and all metadata
products. Retained metrics/hashes in the metadata-schema receipt. Production
financial source/classes still unchanged and checksums reverified. Full all-year
metadata/reporting acceptance remains pending after financial processing.

**Wave1 complete; wave2 active:** FY03–FY06 all passed financial controls and
published FINANCIAL_YEAR_COMPLETE. FY06:16,239,790 journal rows,1,505,363 ledger
rows,565,437 exact GL keys, one posting input open. FY07/08/09/10 now run on
verified live JVMs47213–47216 in group42994/session11522. Second-wave gate:
289,682,012KiB free,160,823,749KiB worker reservation plus40GiB reserve. No
financial class changes. Keep isolated metadata patch pending until financial
completion; full controls/reporting/results acceptance still pending.

**FY04/FY05 complete; metadata preflight defect isolated:** Full replay has passed
financial controls for FY04 and FY05; FY03/06 still posting. Historical fund refs
have5 columns, v6 generated3; current dimensions equality check would fail.
Existing-class falsifier fails exactly that case (2/3 pass); isolated prefix-schema
repair passes3/3 and preserves all actual fields/empty missing tails. Production
source/classes remain frozen and checksums reverified. Patch/tests/receipt in
`data/test_evidence/phase2_derived_baseline_20261116/metadata_schema_fix/`.
Apply only after financial workers finish; then resume metadata/reporting using
successful partitions. No full acceptance or financial replay required yet.

**Full four-worker fused replay active:** Session11522, group42994, root
`session-run.tmp/phase2_fused_baseline_v1`, launched from `da99dfe` with unchanged
admitted `a0dae7c` financial classes. FY03/04/05/06 statuses and four live JVMs
(43062–43065) confirmed. First wave budget116,415,527KiB plus40GiB reserve;
315,384,272KiB free at admission. Existing dashboard window504 switched to full
run. Next financial waves, global controls, dimensions and reporting are automatic
and gated; all full acceptance/result review/Zenodo script remain pending.

**FY03 admission completed:** v3/session11936 exit0; native+combined GL controls
passed, 13,850,802 journal rows seen by both actual posting observers, one input
open, 1,105,396 ledger rows, 364,216 GL keys. Process elapsed663.05sec,
maximum RSS709,038,080 bytes. Evidence in
`data/test_evidence/phase2_derived_baseline_20261116/fused_admission_v3/`.
Admits the next bounded full replay; not full population/report acceptance.

**FY03 native gate passed; fused posting active:** Admission v3 produced the exact
retained FY03 GL SHA-256 `f86fafe44e6fb6e0e3a1878001cf6bb02fa59af63b223cf62dda2d6f15d98160`.
Source controls: 13,508,560 historical plus 342,242 wholly generated journal rows;
posting consumes their 13,850,802 combined rows. Source cache: 29,248,690 hits,
567 misses, peak567/4096 entries. Final combined GL/posting/resource acceptance
pending; partial evidence under `.../phase2_derived_baseline_20261116/fused_admission_v3/`.

**Two-worker controller fixture passed:** Actual Bash controller executed two raw
years in one wave, verifying 16 historical + 8 wholly generated = 24 journal rows
and exact GL controls. Missing-reference fixture caused the worker failure and
isolated scheduler group stop (exit143), without shared completion. See
`data/test_evidence/phase2_derived_baseline_20261116/controller_fixture/`.
Real FY03 v3 remains active; full scheduler/resource/report acceptance pending.

**Corrected real-year admission restarted:** Frozen `a0dae7c`, session 11936,
`session-run.tmp/phase2_fused_admission_v3`; starting resource gate passed with
321,813,064 KiB free, 29,217,327-KiB worker budget and 40-GiB reserve. Dashboard
window 504 selects v3; class hashes recorded. Native/combined GL controls,
posting/permutation and resource acceptance remain pending. No timing claim.

**Real-year gate caught invocation mismatch:** Admission v2 source counts/cache
checks passed, but strict native GL hash correctly failed before posting. New
wrapper used long years2003/2031; real Bash adapter contract is03/31, affecting APA
period/date formatting. Corrected parameter and reference fixture; 47 tests pass
with explicit 0031-period/date assertions. Native hash gate unchanged. Fresh v3
admission next; failed attempts are not full acceptance. Details in audit register.

**Date hot-path correction verified:** Stopped first fused admission after five
JVM samples showed four in date parsing/exception creation. No financial failure
or accepted full-year result. Added equivalent ISO dispatch, bounded positive/
negative date cache (4,096 entries, key limit 128 chars), and period memo (64).
Kept the narrower attribution parser unchanged. 47 tests pass against the frozen
parser and financial/report controls; fresh real-year admission follows this
checkpoint. Prior stopped attempt and stacks preserved under `date_hotpath/`.

**21:40 AZT real FY03 fused admission active:** `f53ac26`, execution session
37834, driver 36376/worker 36419, root `session-run.tmp/phase2_fused_admission_v1`.
Input hashes/AC and provisional ~28-GiB worker budget plus 40-GiB reserve pass
(~315 GiB free). Compiled Scala runs directly at 2-GiB max heap/one active CPU;
live minute process/storage samples and 40-GiB process-group stop enabled.
Dashboard switched to actual fused profile. Native/combined controls, actual
RSS/scratch acceptance and subsequent scheduling/reporting remain pending.

**Fused financial build ready for real-year admission:** 45 tests pass after
resource cleanup checks. FusedFinancialYear includes original-pair native GL
hash checks, shared source sort, actual posting observations, bounded permutation
fan-in and exact combined GL/row controls. New admission wrapper runs compiled
Scala directly with 2-GiB heap/one logical processor and 40-GiB live scratch stop;
FY03 provisional worker budget ~28 GiB, not a measured footprint. Fused dashboard
shows shared/in-Post work without implying separate scans. Freeze this checkpoint,
then run real FY03 before any four-worker/full-corpus admission. No cost claim.

**Owner reprioritization — fused implementation now:** Stop v2 before full
completion; this is synthetic generation proof, not a cost-curve measurement.
Verified process group 26340 terminated; session 21872 exited 143. Marked
`STOPPED_BY_OWNER_REORG`; preserve completed raw controls/interrupted attempt.
Implement/verify the [fused process contract](../../docs/PHASE_TWO_FUSED_PROCESS_CONTRACT.md)
on bounded fixtures before new full admission. Pair normalization before initial
sort, shared Pay/PO sort, GL/permutation observations in posting; required bounded
reductions remain explicit. Preserve Paper 1 independent/default path. Goal active;
no large replay currently running, no fused success claim or Q2/publication.

**21:21 AZT bounded source slice:** Shared pair-policy exit and pre-sort APA/PO
output exits now feed one bounded shared financial sorter. New named fixture
matches independent journal multisets and actual ledger/GL/permutation/report
outputs; 26 tests pass, including unchanged baseline. Posting observers/native
control branch/full orchestration remain unimplemented. Evidence in
`phase2_derived_baseline_20261116/fused_source_tests.txt`; no full admission yet.

**21:32 AZT fused financial fixture:** Posting now supplies actual journal-read
observations to shared GL/permutation accumulators. The no-reread falsifier and
bounded permutation merges pass; complete FusedFinancialYear adds native raw-pair
GL hash and combined row/GL controls. 45 tests pass across eight suites. State
caps are explicit; GL cap overflow fails instead of spilling. Actual FY03
resource/control admission and full controller/reporting remain pending; no cost
claim. See `fused_financial_year_tests.txt` and the audit register.

**20:55 AZT — corrected full v2 active:** `465fe21`, execution session 21872,
root `session-run.tmp/phase2_derived_baseline_v2`; fresh raw replay, not an in-place
retry. Frozen hashes/AC/starting gate passed (~326 GiB free); stage reserve and
monitoring enabled. Live Terminal dashboard restored stage columns and compact
class rows; active pointer selects v2. V1 failure remains preserved. Full financial
and reporting acceptance pending. Owner has resumed the persistent app goal;
autonomous agent follow-through and the financial driver are both active.

**Owner resumes, evening 2026-11-16 AZT:** V1 stopped at posting because the
launcher did not seed its isolated generation with the prepared merged journals.
Preserved failure logs prove the missing consumer input; no combined acceptance.
Fixed only the Bash handoff (`--seedFromCommitted`); actual Bash-to-Scala test
passes (1,520 journals consumed, ledger/GL/permutation produced, input hash
unchanged), alongside 22 unchanged baseline tests plus the integrated fixture.
Fresh full v2 replay follows the correction checkpoint; no Scala financial change.
Dashboard restored stage/time/count columns, with historical/generated/combined
class rows. Queued years stay compact; active-year counts expand below each row.
All previous active-v1 statements below are superseded; full acceptance pending.

**Post-reboot launch, 2026-11-16 15:26 AZT:** Prepared driver from `3f2e3ab`
is active in execution session 25831 at `session-run.tmp/phase2_derived_baseline_v1`;
initial stage `historical_03`. Input hashes, AC and 300-GiB start gate passed
(~346 GiB free). Caffeinate, minute process/storage monitoring and 40-GiB stage
gates enabled. Post-reboot cloud-service contention observed; timing exploratory.
Initial detached launcher exited before admission; persistent launch is the actual
attempt. Full controls/interpretation pending; preserve engine/config while active.
No Q2 evaluation or publication. This supersedes reboot-wait instructions below.

Owner requests autonomous continuation while away. Unified live terminal display:
`bash scripts/dashboard_full_corpus.sh` automatically selects this attempt;
`--derived [absolute-root] [seconds]` selects explicitly and `--legacy [seconds]`
retains the original view (also selected by VA_LOGS/VA_OUT overrides). Display
refreshes every 30 seconds; it reads logs only. Syntax and one-render checks pass.
Financial driver/config are unchanged. Autonomous monitoring and validation active.

First full-scale year progress: native FY03 produced 13,508,560 journals and a GL
whose hash matches retained FY03 exactly. Wholly-generated SY01 produced 342,242
journals; historical normalization is active. See the pending
[execution receipt](../../data/test_evidence/phase2_derived_baseline_20261116/README.md).
These are intermediate checks; combined posting/full-corpus acceptance is pending.

**16:30 AZT:** FY03 normalization completed with all 13,508,560 journal rows
preserved, 2,232,134 source groups reassigned and bounded sort buffers. Peak RSS
1,051,447,296 bytes; process wall 2,995.93 seconds. Combined SY01 posting is active.
Compact controls/sort metrics/log retained in the pending execution receipt.
All-year financial controls and reporting remain pending; no new cost-point claim.

**Latest owner sequence:** Complete integration preparation and bounded checks,
make a preparation commit, wait for owner reboot, then run fresh raw
transformation/posting/reporting. Validate/iterate as needed and commit accepted
results separately; prepare a Zenodo upload script after validation. See
[derived baseline contract](../../docs/PHASE_TWO_DERIVED_BASELINE_CONTRACT.md).
The earlier pre-commit-run requirement and 280,369,115-row simple append are
superseded. Exclude 49,091 reused financial copies from the additive source set;
apply fictional attribution to eligible original historical records. Conditional
journal count 266,319,818; ledger/report counts remain unknown.

Authorized retirement of prior derived corpora completed. Original raw VA data,
v6 package, historical report tables, GL/control summaries and preparation
snapshots are retained in their declared locations. Historical report path is
preserved by symlink; about 345 GiB free after preparation. No cloud movement.
Wholly-source subset completed: 2,394,936 retained and 49,091 copies excluded.
Historical SJE normalizer, metadata, financial controls and check-default runner
implemented; 25 focused tests and unchanged 22-test baseline pass, including the
actual raw-to-sequential-reporting fixture. See the
[preparation receipt](../../data/test_evidence/phase2_derived_preparation_20261116/README.md).
Full admission/validation awaits reboot. No large run before reboot,
Q2 model work, Control read or Paper 1/2 edit.

**Owner scope correction:** The intended pre-commit full validation combines the
historical corpus and synthetic addition. Completed v6 is addition-only validation,
not the requested combined run. Expected retained reporting-input sum:
273,380,488 + 6,988,627 = 280,369,115 journal/ledger rows. Preserve both completed
receipts; do not relabel either as combined evidence. Integration must declare
population/source namespaces, identity upgrade application, historical versus SY
calendar semantics and reused-activity provenance before the run. Re-admit storage
for the combined workload; the v6-only 26.37-GiB forecast does not cover it. No
commit or additional execution yet; combined validation and paper interpretation
remain outstanding. This supersedes the broad readiness claim below.

**Completed Phase 2 v6 — ready for owner validation:**
[Full receipt](../../data/test_evidence/phase2_generation_20261116/full_v6/README.md)
and [Paper 3 addition](../../docs/tds-evidence/phase2-generation-paper3/README.md).
10,000 components/SY01–SY14; 2,444,027 financial sources, 280,000 responsibility
records, 4,888,054 SJEs and 6,988,627 reporting financial rows. One uninterrupted
financial/report workflow; all source/hash/history/conservation/reconciliation
controls pass. Original/public/actual nominal classifications match for all 49,091
reused expenses. Their 5,744 invented suppliers include 2,966 multi-year and 2,670
multi-AFO suppliers. Fifteen frozen source/identity tests and two adversarial
read-only audit tests pass. Actor IDs are independent of activity seed; no natural
ordering fields are encoded. Broader AIM inference/forecasting sufficiency and
target GenevaERS runtime gaps remain open.

Retained root 27.93 GiB, reusable inputs 6.83 GiB, free space 73.16 GiB. A
comparable same-input next pass budgets 26.37 GiB with 25% margin and leaves
46.79 GiB free, above 40 GiB. No offload/deletion needed; new Phase 3 engine/model
scopes need their own admission. Original Phase 1 results remain untouched; its
separate identity registry/utility has not been applied as a full historical replay.
No Q2 evaluation, Control read or private manuscript editing. The checkpoints
below retain chronology; their active/pending statements are superseded here.

**Full Phase 2 v6 active:** `session-run.tmp/phase2_full_v6` runs frozen generation
for 10,000 components/SY01–SY14, then one actual financial/report workflow and
source/storage assessment. Corrected v6 pilot passed; its FY31/FY32 GL and
cross-vendor aggregate report are byte-identical to v5. Population identity is now
independent of recipe seed (15 focused tests pass). Completed v5 scale admission:
350,326 sources, 700,652 SJE rows, 1,020,536 reporting financial rows, zero
reconciliation failures, 4,301,916 KiB retained. Full admitted at ~100 GiB free
with a conservative 35.9-GiB run budget and 40-GiB stage floor. Preserve frozen
main code/config/driver while active. Full/Phase 3 acceptance remain pending;
no Q2 model, historical replay, archival or deletion.

**Active Phase 2 preparation, 2026-11-16:** Owner resumed autonomous execution.
The [current plan](../../docs/PHASE_TWO_EXECUTION_PLAN.md#active-revision--autonomous-execution-resumed)
supersedes discussion pauses below. Phase 1 opaque identity registry: 65,716 old
keys, unique mapped identities, three special/unresolved keys preserved; actual
bounded post/GL equivalence tested, no historical replay. Variable calibrated
100-component/two-year generation and actual posting/reporting passed. Thirteen
focused tests pass. Read-only bounded zero-vendor activity selection is finishing;
combined two-class admission and full 14-year run remain pending. Keep the original
corpus and failed/interrupted prototype receipts. Phase 3 disk reserve is a gate;
no retained corpus deletion, forecasting model or Q2 evaluation is authorized here.

**Combined pilot accepted:** `session-run.tmp/phase2_combined_profile_v5` completed
without orchestration interruption: 100 components/SY01–SY02, 11,147 financial
sources, 22,294 SJE legs, actual posting/report reconciliation and cutoff/source
controls. Allocated root 251,860 KiB. Initial 14-year selection completed read-only;
conservative v2 retains 49,091 expenses with signed amounts and source periods.
The 10,000-component/two-year combined admission is active under
`session-run.tmp/phase2_combined_admission_v5`; full generation awaits its measured
storage/financial/report gates. Permanent compact receipt is in the Phase 2
evidence directory; no historical financial replay.

**Post-reboot restart, owner requested:** 18 verification tests pass across three
matched suites, including indexed versus sorted/sequential report equivalence.
Corrected the new fixture's missing `reportProfile=expanded` (previously selected
legacy views before reduction). Detached driver PID 1984 is active under
`session-run.tmp/report_sorted_v3_20261115/reboot_attempt/`, with caffeinate,
minute process/storage samples and a 20-GiB low-scratch stop. FY2012 sort/report
and connected checks gate automatic FY03–FY16 sort/report over retained Run 1
financial outputs. No financial replay or archival yet. AC attached; prior
battery throttling is an owner hypothesis. Completion remains pending.
The older three-execution driver below remains stopped.

**Running, 2026-11-15 13:53 AZT:** Three synthetic-reference v2 executions plus
expanded reports launched locally on frozen b540e5e, PID 86722, with caffeinate
and minute monitoring/20-GiB scratch stop. Root
`session-run.tmp/synthetic_reference_corpus_v2_20261115/` holds status, logs and
live storage/process samples. OneDrive archival is armed only after all three
evaluations and comparisons pass. No archival copy started yet. Preserve HEAD
and code while the queue runs; completion/results remain pending.

**2026-11-15 corrected real-year admission passed:** All financial/source-policy,
actual report and cardinality checks pass; [receipt](../../data/test_evidence/synthetic_reference_corpus_v2_20261115/README.md).
FY2012 has 17,592,858 zero movements and 335,103 zero posted keys; all receipt
legs remain zero and GL is unchanged. Report checks: 1,031,381 reconciliation,
20 history, 548,608 conservation PASS; 23,292,369 financial rows covered. Extract
and reduce 24.7 minutes, 3.2 GiB retained, peak RSS 1.25 GiB. Ready to launch three
identical full executions plus reports with live 225-GiB/first-run-allocation
admission and a 20-GiB low-disk stop. One-to-two-day planning sensitivity; no
same-day guarantee or new formal cost point. Verified sharing preserves every
result/profile path and byte; no local result deletion. Archival follows success.

**2026-11-15 canonical quote boundary:** Corrected FY2012 financial/source-policy
checks pass: all 2,745,656 receipt legs zero; GL byte-identical across the identity
policy change. Reporting exposed literal quotes in canonical SJE fields being
misread as RFC quoting. ReportingOrder now follows the existing literal canonical
contract for movement/balance/opening while retaining strict CSV for dimensions.
47 tests pass, including actual post/report exact-quote preservation. Reporting
only is replaying from the same committed inputs into `fy12/report_literal_v3`
under the corrected admission root. Earlier failed report scratch is retained;
full-corpus admission and OneDrive archival are still pending.

**2026-11-15 source-policy correction during admission:** First FY2012 profile
passed monetary controls but exposed legacy REV master aliases attributing
2,452,576 agency-grain receipt SJE rows. It is not admitted; financial/profile
evidence and stopped report scratch remain intact. New receipt-safe preparation
preserves the original master, excludes typed REV aliases with lineage, rejects
remaining agency-key/name collisions and requires actual receipt SJE IDs to stay
zero. No financial engine code changed. 46 regression tests and four focused
preparation checks pass. Corrected fresh FY2012 replay is now under
`session-run.tmp/corpus_admission_20261115_receipts_v2/`, with caffeinate and
minute-by-minute passive monitoring. Full queue admission is still pending.

**2026-11-15 autonomous execution preparation:** Owner authorized three executions
of the synthetic-reference corpus with expanded reports, evaluation and verified
OneDrive archival, and explicitly authorized a new preparation path after the
excluded-draft dependency was found. New
[v2 contract](../../docs/SYNTHETIC_REFERENCE_CORPUS_V2_CONTRACT.md): assignments
come from actual committed SJE/ledger IDs through bounded literal sorting and
declared synthetic template cycling. No excluded artifacts are consumed.
Unchanged baseline 42 tests passed (one environment-dependent case canceled),
two new preparation tests passed; actual connected reporting passed 26
reconciliation, 20 history and 96 conservation checks. FY2012 current-policy
financial/report admission profile is running with caffeinate under
`session-run.tmp/corpus_admission_20261115/`. Full execution/time/scratch admission
and archival remain pending; these are exploratory results, not new cost points.


**2026-11-15 zero-key practicality measured:** [Receipt](../../data/test_evidence/component_pilot_0304_20261115/zero_key_projection/README.md).
Three actual report probes passed under fixed 1-GiB heap/four logical CPUs.
Historical zero workload is 185.3M rows; current-policy sensitivities 215–222M
are not a fresh census. Matched-density zero-only report projection 3.2–3.3 h,
2x merge-depth sensitivity 6.4–6.6 h; distinct-heavy stress 10–11 h, not an expected
interval or guaranteed bound. Counts, input widths, key/output cardinality and
scratch must be profiled on a representative current real year before full run.
Do not fabricate vendor IDs to evade the hot group. No full-corpus/cloud run.

**2026-11-15 next test prepared, not executed:** Official FY2012 General Fund
anchors and six signed closing-balance bridge items verified from published
statement sections G (page 50) and L (pages 174/177); three offline Scala checks pass. [Receipt](../../data/test_evidence/component_pilot_0304_20261115/anchor_preparation_2012/README.md).
Food-stamp estimate excluded as Federal Trust scope. Prepared a 1% synthetic-only
panel and 90/3,000/30,000-event ladder; see the existing pilot contract and
`data/synthetic/component_anchor_2012_v1/`. Before launch implement calendar,
anchor-ordered calibration, sorted uniqueness/registry emission, bounded merge
fan-in and manifest-driven controls; do not raise fixture caps alone. Processing
stays local; owner stopped Dropbox and left OneDrive as a possible verified archive.

**2026-11-15 lineage-v2 bounded continuation:** [Receipt](../../data/test_evidence/component_pilot_0304_20261115/README.md#lineage-v2-continuation-after-consolidation-2026-11-15).
48 relevant tests passed. Actual FY2003/04 pipeline verifies all 30 financial
source locators, two balanced legs each and original document/rule versions;
four ledger/GL files are byte-identical to v1 and all 50 generated inputs match.
Corrupted locator/rule fixtures correctly fail. This closes v1's specific lineage
checks at fixture scale only. Permutation includes audit fields, so metadata
changes its capacities; financial keys/counts and provenance cardinalities pass.
Next: verified financial-anchor coverage and the next scenario/scale contract;
do not treat the 4,096-row generator as corpus-ready or adopt the excluded draft.

**2026-11-15 reflection:** Appended “From vendor enrichment to a connected
experimental foundation” to [Codex reflections](CODEX_REFLECTIONS.md). It records
the owner's component/topology, tentative relationship, financial grounding,
experiment-phase and context-management insights, distinguishing interpretation
from bounded pilot evidence. Qualitative CKB-side context only; no new execution
or Control disclosure, and no change to the next implementation gates below.


The [strategy](../../docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md) owns the roadmap:
Phase 1 direct VA corpus, Phase 2 vendor-centered synthetic work likely informing
Papers 3/4, Phase 3 broader topology from tentative allocations to reclass.
The [generation proposal](../../docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md) owns
wider design; the [pilot contract](../../docs/COMPONENT_PILOT_0304_CONTRACT.md)
and [evidence](../../data/test_evidence/component_pilot_0304_20261115/README.md)
bound the implementation claims. The following describes v1 at `213b20f`;
the v2 lineage checks are recorded above. Context order → determining-key assignment
sort/merge → entity temporal order reached the Technical Transform Layer (TTL), which
standardizes source records,
purchase-order (PO) processing, posting/GL/permutation
and expanded reporting. 32 unchanged baseline and four generator tests passed;
36 events, 30 financial, 60 balanced SJE rows, 96 conservation checks and 20 history
oracles passed. At v1, Virginia Auditor of Public Accounts (APA) event-ID lineage and PO
rule lineage were partial; FY2003/04
VA financial anchors are unverified. No payroll, scale, AI or new cost point proved.

Paper revision proceeds independently in separate sessions under the
[member editing handoff](MEMBER_REPO_EDITING_PLAN_2026-11-14.md), including phase
introductions before 01/02, 03/04 and subsequent boundaries. Moving B1/B2 into
CCP/AIM reorganizes ongoing work; it does not close unresolved research. Private chapters
stay outside this repository.

[Document map](../../docs/README.md) classifies plans, contracts, evidence,
reflections and superseded proposals. [Consolidation receipt](../../docs/archive/consolidation_2026-11-15/README.md)
records retained snapshots and checks. [Dated prior status](../../docs/archive/consolidation_2026-11-15/tracks/D-control/STATUS.md)
preserves the full decision/exposure chronology and unaccepted proposals.
[Codex reflections](CODEX_REFLECTIONS.md) and the [working list](CODEX_PHASE2_WORKING_LIST.md)
remain CKB-side qualitative context, outside the Control package; no evidence upgrade.

## Next actions and decisions waiting
**AIM redesign, 2026-12-10 02:55 AZT (Bob, owner direction):** AIM is two tests (Loss, Prior), separate from CCP, with its
own corpus run. Draft v3 generator gate and run plan are written and **awaiting owner approval**; no code changed, nothing
run. See [AIM two tests and CCP separation](../../docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md),
[v3 gate](../../docs/AIM_GENERATOR_V3_GATE.md) and [run plan](../../docs/AIM_RUN_PLAN.md). CCP results are unchanged.



**Owner clarification, 2026-11-15 09:26 AZT:** The downloaded VA corpus run is
complete; retained historical evidence/Gold (including OneDrive) remains the
record for that measured workload. The next requested run is the prepared
synthetic-reference corpus, supporting the Phase 1 conclusion and preparation
for Phase 2 Q2 development, not another direct-VA baseline. The
[current pre-run checklist](../../docs/FULL_CORPUS_RUN_CHECKLIST.md#current-run-selection--owner-clarification-2026-11-15)
now distinguishes these workloads. Later parser/lineage/reporting changes mean
HEAD must not be assumed identical to historical measured code. Synthetic
admission remains pending; no full run launched or OneDrive copy made this session.
Older excluded assignment drafts/artifacts remain outside accepted execution.

**Draft cleanup, 2026-11-15:** Owner authorized deleting the unused assignment
draft. Only its own uncommitted launcher and historical records referenced it.
Removed the untracked Scala source and restored the launcher to its committed
version; no active dependencies remain. This supersedes earlier preserve-draft
instructions. Accepted component generation/reporting code is unchanged.

**Session boundary, 2026-11-15:** Owner plans a fresh corpus-run session. Start
with current status/reflection and checklist; validate representative current-year
zero counts/key diversity, source policies and live time/scratch before launch.
No full run started. Use local execution/caffeinate/monitoring if admitted; any
OneDrive archive follows success and verification. Old assignment drafts stay
excluded. Measured checkpoint `6b6a561`; document transition through `b0c667d`.

1. In a separate implementation session, review pilot limitations and define the
   next versioned scenario/schema/adapter slice before scale-up. Resolve explicit
   corpus lineage and verified financial-anchor coverage; the v2 fixture checks
   above do not establish corpus-scale admission. Responsibility evidence is not
   payroll. Preserve observed inputs and separate withheld truth from AI evidence.
2. Before larger execution, satisfy architecture gates, actual downstream-consumer
   checks, key/date/identity contracts, measured disk/scratch admission and bounded
   reporting controls. Fixture success does not establish corpus capacity or
   target GenevaERS support. Do not adopt the excluded older assignment draft.
3. Continue independent writing sessions from the member handoff. Paper mapping,
   later introduction filenames and experimental questions remain open.
4. Develop questions/evaluation criteria after versioned data inspection and
   foundation work; consult Bob before Q2-draft (the first recorded version of the next question set). No Q2-final package has been
   approved or sent. Reclass engine work is outside current preparation.
5. Phase 1 comparison remains open under [COMPARISON_PLAN.md](COMPARISON_PLAN.md):
   reconcile revenue, PO quarantine populations, eligible years and timing scope
   before comparison. Hardware is the same class (Intel, 16 GB, four threads);
   recorded CPU detail differs in completeness. Monetary rates/population choice,
   common I/O measure, cold/marginal refinements and independent gold remain open.

[TODO.md](../../TODO.md#track-d-primary-experiment-and-shared-work) retains focused open
work, including PO recovery timing and real-reference ambiguity. Earlier broad
strand plans are historical backlog, not current run instructions. Original
baseline `c3667e4`, expanded financial evidence `17bd5e7`, and bounded pilot
`213b20f` have different populations and scope; consolidation does not merge them.

## Phase 2 design (owner discussion, 2026-11-13; design still requires owner acceptance)

This heading is retained for existing links. Codex extends the CKB; Bob extends
the Control. Access stays one-way: the Control does not read the CKB. Develop
Q2-draft then Q2-final with evaluation criteria; log changes, proposer and exposure.
The Control receives only the approved final questions/criteria, data and allowed
specifications. Owner's headline measure is total Phase 1 + new capability work,
recording any Phase 1 definition changes. Incremental physical passes, sorts,
rows/bytes, time, per-process memory, storage and reconciliation explain cost.
Cold/marginal reporting and simultaneous cold questions remain proposals, not
adopted gates. The [preserved discussion](../../docs/archive/consolidation_2026-11-15/tracks/D-control/STATUS.md#phase-2-design-owner-discussion-2026-11-13-design-still-requires-owner-acceptance)
retains detailed qualifications, isolation limits and unaccepted refinements.

Control implementation `892a068` and official evidence are historical frozen
results, not independently reverified here. Preserve the official Control database
pending owner retention direction; obsolete blind Part B requires redesign.
No revised-paper disclosure is authorized. The introduction was deliberately
withheld; this CKB-informed session must not become the Control builder.

## Digest procedure (the context saver)

- Latest recorded Codex digest: **`ab0f7f0`**. On an authorized future reading,
  inspect only `ab0f7f0..origin/main` changes and record reader/revision in the
  [baseline/exposure record](../../docs/COMPANION_BASELINE_RECORD_2026-11-12.md),
  section 2. Delivery, confirmed reading and incorporation are separate events.
- Bob's earlier receipt at `3c50c19` is distinct. No new Control checkout was read
  for consolidation. Digest only when Control changes are relevant to the task.
- Do not write into Control without owner instruction. Existing hook tests do
  not verify live hook loading, memory isolation or OS enforcement. Keep CKB
  reflections/private plans outside its delivery package.
- Owner pointer to the baseline and future results-evaluation commit in Control's
  handoff remains open; do not imply that evaluation commit exists.

**Restart timing qualification:** owner reported sleep during battery-symbol
troubleshooting. Post-wake driver 1984 and Java 2510 remain active (95.7% CPU);
caffeinate assertions remain present. Monitor gap 06:39:27Z–06:41:06Z; exact sleep
duration unverified. Run continues; elapsed timing is sleep-interrupted exploratory
evidence rather than an uninterrupted timing replicate. Attempt operator_events.log
records the observation.

**Full-corpus reporting released:** FY2012 sorted/sequential extract, reduction
and ConnectedViewsCheck passed. Driver entered CORPUS_SORT at
2026-11-16T06:52:30Z (2026-11-15 23:52:30 AZT), over retained FY03–FY16 Run 1
financial outputs. Corpus analytical completion/controls remain pending. Live
status/logs remain under report_sorted_v3_20261115/reboot_attempt.

**2026-11-16 monitoring:** FY03–FY09 reporting sorts completed (seven of fourteen
years); corpus analytical pass remains pending all sorts. Requested live Terminal
dashboard opened using `session-run.tmp/report_sorted_v3_20261115/dashboard.sh`
(30-second refresh, reads only logs/storage samples). Run remains active; no
financial replay or archive. Owner requested an open monitoring turn.

**2026-11-16 01:12:15 AZT — corpus report active:** All fourteen years completed
ReportingSort with 28 source files, 273,380,488 rows and 94,710,620,118 bytes;
row/byte conservation passed for every sort. Sort stage 2026-11-15 23:52:30 to
2026-11-16 01:12:15 AZT (79m45s wall, exploratory host conditions). Driver has
started corpus sequential expanded 5v, followed automatically by 5r, connected
checks and summary. ~143 GiB free at transition; 20-GiB monitor stop remains.
Final controls/completion, further independent executions and archive remain open.

**2026-11-16 04:41 AZT:** Full-corpus sequential 5v completed: 273,447,217 input
rows including dimensions, 65,716 vendor groups, zero reconciliation failures;
one financial input pass, zero index blocks/bytes, bounded spill and 1,400,717,312
bytes peak RSS. Extract elapsed 12,541.5 seconds (~3h29m); 5r reduction active.
217,406,124-row largest group processed without inventing identities. Final
ConnectedViewsCheck/summary remain pending. Monitor's last sample 04:38:32 AZT
preceded a du-versus-spill-cleanup race; restarted around 04:42 with samples
preserved and unknown allocation on transient du errors, keeping independent disk
stop active. Engine source unchanged. Sampler PID 35208, driver 1984.

**2026-11-16 04:46:40 AZT — corpus reporting complete:** CORPUS_EVALUATED published,
driver rc=0. Connected checks pass for all 273,380,488 financial rows, 11,835,781
reconciliation rows, 20 history oracles and 2,102,912 conservation rows. Final
census includes 71,119,226 temporal-cut and 12,985,882 attribute-total rows.
Permanent receipt: data/test_evidence/report_sorted_v3_20261116/ (repository root).
This completes expanded reporting for retained Run 1, not three independent
executions. Runs 2/3 and OneDrive archival have not started; about 109 GiB free
at completion. Prior monitor restart PID was 35362 (35208 did not survive launch);
samples resumed 04:43:20 AZT. All prior timing/host qualifications remain.

**Owner priority clarification, 2026-11-16:** Further identical executions are
not the next useful step. Owner wants newly generated synthetic inputs inspected
before starting Q2 development. Completed reporting establishes corpus-scale
analytical execution/conservation over existing VA-derived financial outputs and
synthetic reference assignments; it does not establish a newly generated economic
scenario corpus. Defer runs 2/3; focus next on the component generator and an
inspectable versioned synthetic sample. Existing FY2012 anchor/scale preparation
still requires the calendar, calibration, registry, bounded merge and manifest
checks declared in COMPONENT_PILOT_0304_CONTRACT.md before enlargement. No new
synthetic corpus generated by this clarification; Q2 remains unopened.

**Paper revision input prepared, 2026-11-16:** Owner requested using the completed
reporting execution in the Paper 1/2 updates. Added
`docs/tds-evidence/reporting-20261116-paper-updates/README.md` with suggested
passages, exact population and stage boundaries, output/control table,
claim–evidence mapping and qualifications. Linked it at the top of the member
editing handoff. No private chapter edit, circulation, new model result or engine
change. Full-corpus completion is evidence for this reporting workload only;
new synthetic generation/inspection remains the next execution priority.

**Q2 preparation discussion, 2026-11-16:** Owner proposes a complete, self-contained
new synthetic corpus for Phase 2, using the completed reporting results to guide
generation, replacing most unresolved parties within the fictional population,
and considering a later Zenodo release. This revises the earlier companion/mixed
population proposal as a design direction under discussion; no generation or
publication launched. Keep original VA evidence immutable. Separate aggregate
calibration evidence from invented entity connections, distinguish vendor,
employee and revenue-party roles, and retain deliberate missing-identity cases.
The reported 220,909,208 unattributed input rows are not a count of unidentified
vendors. Next useful preparation: versioned calibration/scenario contracts and a
self-contained inspection sample before full-scale generation and Q2 freeze.

**Q2 corpus and AIM design extension, 2026-11-16:** Owner adds component business
model outputs across historically disconnected process systems, later evidence
completing tentative outcomes, and forecasting/risk under projected recasts and
temporary future-dated references. Added docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md
and linked the strategy/generation proposal and AIM status. Includes candidate
source-system improvements, matched source-quality experiments, historical versus
later-known views, outcome lineage, conditional-versus-probabilistic evaluation
and accounting boundaries. Owner maps later AIM work to Papers 5/6, Phase 3, with
possible new Paper 5 engine outcome-reconciliation work. Explicitly design_only;
no implementation, new corpus, training or target-runtime support claim. Paper
1/2 edits proceed in independent sessions; no private manuscript or Control read.

**AIM design scope clarified by owner, 2026-11-16:** Preparation has not included
extensive design of the envisioned AIM models or their features; their eventual
form remains unknown. The focus is imagining source-data conditions that might
support possible functionality. Updated the corpus requirements, strategy,
generation proposal and AIM status so functional hypotheses and suggested
comparisons are not presented as completed model/feature design. No model or
corpus execution; existing historical AIM evidence unchanged.

**Shared checkpoint for ARM writing, 2026-11-16:** Owner requested commit/push of
reporting code/evidence, Paper 1/2 revision input and current Q2 source-condition
design. Reporting source hashes and retained sorter match; recorded 18 tests and
corpus controls pass, Bash syntax/whitespace checks pass. Compact cited logs are
included despite the generic log ignore. ARM can follow MEMBER_REPO_EDITING_PLAN
and the reporting addendum without copying the large execution datasets. Synthetic
preparation remains the local next work; new AIM model/feature design is still open.

**Phase 2 inspection preparation from `38a41c6`, 2026-11-16:** Added
[corpus specification v1](../../docs/PHASE_TWO_CORPUS_SPEC_V1.md),
[calibration map v1](../../docs/PHASE_TWO_CALIBRATION_MAP_V1.md) and
[self-contained inspection package](../../data/synthetic/phase2_inspection_v1/README.md).
The hand-authored sample separates disconnected process evidence, proposals,
late corrections/outcomes, optional modernization fields and private truth; includes
cancellation, censoring and future scenario references. Structural CSV widths,
record references, composite party/reference uniqueness and CSV hashes checked.
This is an inspectable initial slice, not a full-scale generated corpus. Aggregate
reporting anchors calibrate workload planning; unmeasured economic distributions
remain unknown and sample amounts are illustrative. Generator, adapters, cutoff
exporter and outcome consumer remain design_only/not_implemented. Next: inspect
contracts and trace actual Scala producer/consumers before the generator fixture;
then complete coverage and resource admission before full scale. No Python,
financial runtime change, Q2 model evaluation, reporting repeat, Control access,
publication or Paper 1/2 edit. ARM writing remains independent.

**Autonomous Phase 2 execution started, 2026-11-16:** Owner authorized the plan
through full fictional generation, one financial pass, evaluation and justified
versioned iteration, with Paper 3 methodology as the writing outcome. Storage gates
must preserve Phase 3 capacity; no retained corpus deletion without explicit
approval. See docs/PHASE_TWO_EXECUTION_PLAN.md and
[data receipt](../../data/test_evidence/phase2_generation_20261116/README.md).
42 focused tests pass; unchanged pilot financial/reporting outputs pass the resumed
checker. Initial new fixture exposed/fixed a D/C-versus-canonical-D/O validator
assumption; financial engine unchanged and failed evidence retained. Reviewed
100-component/two-year driver active at session-run.tmp/phase2_profile_v2;
full generation/financial run not yet admitted. New Scala source preparation,
external sorting and cutoff/lineage consumers exist; measured financial path
remains existing Scala TTL/ARE/post/reporting. No Q2 model work, Control read,
private manuscript edit, archived-data deletion or cloud copy.

**Owner discussion pause, 2026-11-16:** Owner recalls the early no-natural-bunching
vendor-ID requirement. Current sequential canonical IDs/adjacent-component vendor
assignment fail that requirement despite stable hashed process aliases. Added a
mandatory correction/validation gate to PHASE_TWO_EXECUTION_PLAN.md before full
freeze. Owner suggests artificial IDs with a separate VA crosswalk for real
vendors; mixed-population inclusion remains under discussion, not implemented.
Clarified the proposed FY2031 envelope as an annual fictional activity total,
using shifted historical reporting calibration, not a bond maturity or forecast.
No calibrated fixture/full corpus should launch while discussion is paused;
inspect previously started admission/reporting state before any later resume.

**Synthetic year naming, 2026-11-16:** Owner favors an immediately recognizable
synthetic calendar for results review. Plan now uses short `SY01`–`SY14` display
labels. ISO backing dates, fiscal/month conventions and leap-year behavior require
an explicit versioned mapping before implementation; labels do not indicate AD 1
or an actual future forecast. Discussion pause remains in effect.

**Finance/treasury direction, 2026-11-16 discussion:** Owner proposes these as
useful component domains. Execution plan now records candidate cash/liquidity,
debt/funding, investment/counterparty and financial-planning source workflows.
These require distinct business recipes, role namespaces and temporal/outcome
contracts; no treasury engine or AIM model is implemented by the plan. Initial
slice selection remains discussion work. Execution pause remains in effect.

**Long-term treasury inquiry, 2026-11-16 discussion:** Owner adds future funding
needs and twenty-year proposed-portfolio risk under expense growth and existing
bond obligations. Plan distinguishes historical and forward horizons (illustratively
SY14 cutoff -> SY34 target), contractual liabilities, proposed assets, funding
assumptions and growth conventions. Conditional funding calculations and
probabilistic risk claims remain separate. No new projection/model/financial engine
execution; discussion pause remains in effect.

**CKB/laptop scope discussion, 2026-11-16:** Owner asks to structure expanded
preparation around bounded common-key processes and necessary resorts. Added
[proposed topology](../../docs/PHASE_TWO_CKB_GENERATION_TOPOLOGY.md); current recipe
loop is not promoted to a generalized context CKB. Completed two-year admission
covers 1,440,072 financial rows, 504,072 largest group and zero report failures;
generation/extract process peaks ~1.06 GiB RSS, retained root ~4.8 GiB. Reporting
completed after the documented launcher interruption/resume. These support tested
prototype feasibility, not full treasury/model capacity or a cost point. Identifier,
calendar, recipe diversity and new actual-consumer gates precede full generation.
No new execution while discussion remains paused.

**Zero-vendor CKB refinement, 2026-11-16:** Owner proposes agency or full agency/
fund/object breaks for large unresolved populations and recurring suppliers across
years. Topology plan now separates pre-assignment context processing from post-
assignment vendor/date CKB, with persistent supplier registry/shared memberships,
streamed large groups and explicit block-reuse lineage. Candidate key needs actual
grain/cardinality profiling; no supplier assignment or new run implemented by this
discussion. Original VA data and summary-grain receipts remain unchanged.

**Owner scope/identity clarification, 2026-11-16:** Bounded component/treasury scope
accepted; refunds/reversals optional if inexpensive. Stable vendor identity is an
explicit Phase 1 upgrade to audit/version separately and then preserve in synthetic
work. Distinguish ID recoding, supported real-identity resolution and fictional
zero-record attribution; old baseline remains retained. Plan calls for targeted
affected-result assessment, not automatic reporting repeats. Provenance should be
proportionate: stored bytes/hashes, recipe/seed/map versions, actual reused-block
mappings and financial lineage; no exhaustive random-draw log. Discussion pause
remains; no identity upgrade or new full run implemented by this note.

**Separate synthetic actors, 2026-11-16 owner clarification:** Initial corpus should
use its own stable actor identities and process/event links for traceability;
synthetic activity need not be mixed into existing VA vendors. This supersedes
candidate mixed-actor plans. Phase 1 identity upgrade stays separate; any supported
VA crosswalk belongs there, not as a required synthetic-vendor correspondence.
Aggregate/pattern calibration can inform fictional activity without transferring
actor identity. Plan updated; discussion pause remains in effect.

**Owner resumes autonomous execution, 2026-11-16:** Two synthetic classes accepted:
reassigned zero-vendor activity and wholly generated actors/activity. Both use stable
non-bunched identities; real actors receive no synthetic additions. Active plan
revision supersedes discussion pauses. Start with separately versioned Phase 1
identity audit/upgrade, then CKB-oriented reassignment and bounded operating/cash/
simple-funding recipes, SY labels, sample controls, full admission/execution and
Paper 3 evidence. No Q2 modeling or automatic old reporting repeats. No new full
corpus launched at resumption.

**Phase 1 identity upgrade bounded evidence, 2026-11-16:** Full compact mapping of
65,716 existing reporting keys unique, three special/unresolved keys preserved.
22 baseline and three focused tests pass, including actual post/GL consumption,
unchanged GL and inverse-mapped ledger business equivalence. Existing groupings
preserved without party inference. Explicit vendor-order sort precedes mapping;
financial sort restored afterward. [Receipt](../../data/test_evidence/phase1_identity_upgrade_20261116/README.md).
Full historical replay and AIM comparisons not performed. Shared stable-ID contract
now ready to integrate into the separate two-class synthetic preparation.

**Resumed preparation progress, 2026-11-16:** Shared stable actor IDs, SY source
calendar and bounded variable recipes pass unit/control checks. Actual calibrated
100-component/two-year variable sample completes financial/reporting execution:
3,451 financial sources / 6,902 SJE rows, exact annual controls, dates/posting periods,
source/rule lineage and report reconciliation pass. Receipt subset in
 data/test_evidence/phase2_generation_20261116/variable_profile_v4/.
Read-only bottom-hash source selection is active across retained Run 1 FY03–16,
5,000 eligible zero-vendor expense records/year, bounded sample state; original
financial outputs unchanged. Mixed-class unit tests cover recurring suppliers
across years/funds and joint budget conservation. Actual mixed-class/full execution
still pending frozen selection/admission. Q2/portfolio modeling remains unopened.

Owner follow-up during v2: prior four-CPU scheduling is the target after the
corrected first-year posting gate; host has four logical CPUs/two physical cores,
16 GiB RAM. Owner also questions separate ID/date passes. Code trace confirms
complete journal pairs exist before APA/PO sorting, giving a candidate pair-level
fusion point. Current financial merge cannot rekey vendor IDs without restoring
sort order. Fusion/parallel admission remain unimplemented and must pass versioned
consumer/control/materialization gates; current v2 engine/config remain frozen.

2026-11-17 acceptance preparation: `full_financial/report_acceptance_plan.md`
requires286,277,734 report financial input rows (266,319,818 journals plus
19,957,916 ledger rows), all28 declared partitions and external population checks
in addition to the existing Scala report controls. This is pending acceptance,
not a completed reporting result. Archival/design checkpoint committed58569ea.

2026-11-17 live follow-up: direct JVM CPU advancement and dashboard confirmed;
sorting completed through FY38 (eight of14). Full dimensions receipt retained in
`data/test_evidence/phase2_derived_baseline_20261116/full_dimensions/`, including
product hashes, process RSS/time, sort metrics and physical-line counts.
Compiled reporting class manifest recheck passes. Reporting acceptance pending.

2026-11-17T09:43:27Z monitoring: same driver66386/session84820 and JVM66823
confirmed live; CPU advanced to36m30s. Eight complete reporting year sorts;
ninth (FY39 / FY11–SY09) has active spill files. Dashboard66618 live. Latest
free168,131,088KiB, no monitor alarm. No restart/configuration/class change;
report validation and final deliverables remain pending.

2026-11-17T09:49:44Z count-evidence check: all18 completed sort log records
(nine journal/ledger pairs) match accepted financial producer summary counters,
with no duplicate records. Partial comparison retained at the live root as
`partial_sort_count_comparison.csv`; it is not full report acceptance. Tenth
partitionFY40 active; same session84820/JVM66823 and dashboard66618 verified.

2026-11-17 extraction evidence: direct thread sample confirms active financial
fold; partial spill files appear while summary writers are buffered. Same
JVM82547/session84820 remains live. Empty buffered manifests are not a failure.
Release-script JSON prerequisite now exists as checksum-verified workspace-local
jq1.8.2 (release_tooling receipt), without financial runtime changes. Upload
script itself and final report acceptance remain pending.

2026-11-17 semantic review preparation: report_review_targets.md selects actual
observed, reassigned, wholly-generated and zero-key identities plus a dated
SMALL/LARGE change and source event. These are pending finished-output checks,
not passed report evidence. No financial/runtime modification or model run.

2026-11-17T10:25:31Z verified wait: extraction JVM82547 CPU7m57s/RSS756,524KiB,
session84820 and dashboard66618 live. Bucket partials now include0-6.csv;
latest free125,817,012KiB with no monitor alarm. Configuration unchanged.
Selected semantic checks remain pending finished output; no acceptance claim.

2026-11-17T10:34:33Z verified wait: same extraction JVM82547/session84820 and
dashboard66618 live, CPU16m40s,20 bucket spill files. Latest free125,426,696KiB;
no failure/reserve alarm. Review-target/tooling preparation committed6d4b55d;
final report acceptance/results commit/upload script remain pending.

2026-11-17 population inspection: actual fourteen-year Scala counters show
32,899,526 reassigned /22,707,375 observed /75,158,072 unresolved historical
source groups, exhausting the paired261,529,946 historical journal rows.
The complete eligible population is in scope, not just49,091 reused v6 copies.
Receipt population_interpretation retains original controls and old/new record
inventories. Ledger-row growth is not added transaction count; no exact causal
decomposition or new financial/cost/report-acceptance claim. At10:50:28Z same
extraction JVM82547/session84820 and dashboard66618 live;25 bucket spills,
free125,275,296KiB, no reserve alarm. Final report controls/deliverables pending.

2026-11-17 dashboard activity improvement: active extraction shows current bucket
spill count in the existing status cell; same82-character row, no columns/rows
added. Counts can fall during consolidation and are not completed-work totals.
Actual Terminal793/ttys005 display checked. Only dashboard66618 was refreshed;
new dashboard95648 live, financial driver66386/session84820 and extraction82547
unchanged; reporting class SHA check passes. Receipt dashboard_activity retained.
At11:33:26Z output histories/reconciliation have grown to273–376MB while input
manifest remains buffered; final report/control/semantic acceptance still pending.

2026-11-17 dashboard coverage correction: bucket-only count missed active
synthetic/master partials during finishVendor. Current display counts named
partial-directory/root spill CSVs for extraction/reduction, with unchanged table
width; actual Terminal shows1492 current spills. New display97164, same driver/
extraction and frozen class checks pass. Receipt dashboard_activity updated;
all final report acceptance/deliverables remain pending.

2026-11-17 early semantic observation: actual emitted zero-key coverage row is
unattributed, blank template, analyticalidentity_rekeyedfalse, with150,838,846
mixed journal/ledger input records. Receipt early_report_review retained;
not a transaction count, final vendor total or full acceptance. Recheck final
published generation and all other review targets after completion.

2026-11-17 early observed-target sample: v253147... now emitted withSIM_I000011,
prepared_sorted_assignment_stream and reportingidentity_rekeyedfalse. Original
0000099085 and prepared assignments agree; normalization recordsobserved_rekeyed,
master retains JOURNAL ENTRY.2,487,019 mixed financial input rows, not transactions.
Receipt early_report_review/observed_*.csv; analytical template attribution is not
legal-party resolution. Full date/attribute/final-generation/controls and other
classes remain pending; no result-review completion or maturity upgrade.

2026-11-17T13:38:14Z verified continuation: driver66386/session84820,
extractor82547, dashboard97164 and measurement observer18501 live. Read-only
input offsets81,181,802,496/102,677,962,038 bytes (~79.1%); not completion-time
percent. Free79,478,644KiB, reserve intact. Frozen reporting class manifest
rechecked successfully. Study/initial evidence committed ed5efbb/a6a1e7c.
Selected actual master/SAL/CAR inputs now retained in report_review_reference;
FY-cutoff master semantics distinguished from temporal date modes. Final report
acceptance, concluding study interpretation, validated-results commit and Zenodo
script remain pending. No financial config change or Q2 execution.

2026-11-17T13:40:57Z verified wait on actual session84820: driver66386,
JVM82547 CPU192m41s/RSS805,176KiB, dashboard97164 and observer18501 all live.
Emitted coverage advanced into v519...; actual root reducer inputs73 files /
213,556,055bytes at13:40:14Z. Report attempt allocation47,395,984KiB. Latest
monitor free79,072,588KiB; reserve intact and no new completion/failure marker.
Official Zenodo draft-upload/checksum interface rechecked and recorded in
release_tooling; script implementation still awaits final financial/report
acceptance. This turn is a verified wait, not completed report acceptance.

2026-11-17T13:43:36Z verified wait: same session84820/driver66386,
JVM82547 CPU195m04s and dashboard97164/observer18501 live. Financial receipt
recheck matches all14 producer summaries and28 PASS controls; frozen class hashes
pass. Input offsets82,199,969,792/102,677,962,038B (~80.1%), lastfree77,823,020KiB.
Extraction remains running; report/release acceptance pending. Recheck receipt:
full_financial/live_receipt_recheck_20261117.txt under the baseline evidence root.

2026-11-17 continuation: results cd242fc pushed/remote verified. User approved
exact13-file108.36GiB verified archival; session70988 runs the pinned-manifest
archiver, sorted by size. Only verified originals are removed after decodedSHA
comparison and written/synced receipt. Initial corrupt-gzip fixture caught an
implicit-set-e bug; explicit guards fixed and recovery/resume/corruption-retention
selftests passed before any approved original removal. Upload and manifest Bash
helpers pass offline mocks; source plan85files/186,778,467,131B. No real upload.
Physical payload manifest awaits archival; ZENODO_SCRIPT_READY records script
readiness, not publication or complete payload preflight. Next: isolated Scala
CKB reporting implementation and equivalence fixtures before timing admission.
