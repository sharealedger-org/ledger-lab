# Ledger Lab: Status (read this first)
**2026-12-16 10:25 AZT — Run STOPPED mid-posting at the owner's request; flow in question; mode 3 scope work started in Track D.** Bob, mode 1. Enrichment and prep are complete for FY2003 to FY2016 and kept. Posting ranges 0 to 3 are committed; ranges 4 to 7 are uncommitted `.attempt` directories. `RUN_STATUS` still reads "post running" because the driver was killed, so treat the run as stopped (`RUN_STOPPED` in the run directory). The owner holds that the run is a day-one stream built in day-two shape and that the IL is an efficiency choice. See [Mode 3 scope work](tracks/D-experiment/MODE3_SCOPE.md) and [Day one and day two](tracks/D-experiment/DAY_ONE_DAY_TWO.md) in Track D. The owner expects to pick up at redoing posting once that is settled. Details in the [handoff](SESSION_HANDOFF.md).

**2026-12-16 02:35 AZT — First enriched Virginia run FAILED in prep; Phase 3 back-dating design drafted; nothing running.** Bob, mode 1. `enrich-03` to `enrich-06` completed; every `prep-<yy>` failed at about 00:50 with `Posting period ... is outside FY...` (PO rows dated before their file's fiscal year; check added in `b0508c0`). Years 07 to 16 never ran. Owner: these are back-dated rows, a Phase 3 matter; do not drop them. **Interim fix built and tested (02:50 AZT):** PO source months before the fiscal year post in July of that year, source date kept, flagged `BACKDATE_PRE_FY_MOVED`; 468 tests pass; bounded fixture `RUN_COMPLETE`. **Relaunch needs the owner's go.** **Open (Phase 3):** where carry transactions land. See [`docs/PHASE_3_BACKDATING_DESIGN.md`](docs/PHASE_3_BACKDATING_DESIGN.md) and [`SESSION_HANDOFF.md`](SESSION_HANDOFF.md).

**2026-12-15 23:50 AZT — Identity fixed; profile corrected; source manifest verified; nothing launched.** Bob, mode 1. Padded master ids now resolve to phase 1 registry ids (38,303 of 38,322 recovered); `sbt test` 465 passed, 0 failed; two bounded end-to-end runs `RUN_COMPLETE`; 385 of 385 Virginia source files match the catalog SHA-256; `profiles/enriched_full.profile` now has `enrich=true`. **Open:** launch approval (F), payroll scope, invented parameters, four stale scripts, rest of the audit. See [`SESSION_HANDOFF.md`](SESSION_HANDOFF.md).


**2026-12-15 17:30 AZT — Work committed (`9eb27cf`); audit started, partial; identity map mismatch found; nothing launched.** Bob, mode 1. The identity map keys (9-digit) do not match the 10-digit master ids the code looks up (38,322 of 59,934 miss). Owner decision needed before F. See [`docs/AUDIT_COMMITS_20261202_20261206_20261215.md`](docs/AUDIT_COMMITS_20261202_20261206_20261215.md) and [`SESSION_HANDOFF.md`](SESSION_HANDOFF.md).



**2026-12-15 17:12 AZT — Item D (enrichment) built and run on a bounded fixture; full-corpus profile written; nothing launched.** Bob, mode 1. Enrichment stages `enrich-<yy>` run inside `scripts/run_unattended.sh` (generate, then verify) before prep; three Scala controls pass and their must-fail cases fail; 18 checks in `scripts/test_unattended_parallel.sh` pass; full `sbt test` 459 passed, 0 failed. Profile `profiles/enriched_full.profile`. **Open:** owner decision on the payroll-rule scope (the rule matches the exact word PAYROLL only), invented (unfitted) replacement parameters, the audit, and launch (F). See [`SESSION_HANDOFF.md`](SESSION_HANDOFF.md).

**2026-12-15 13:30 AZT — Unattended driver and partitioned views built; bounded fixtures pass; nothing launched.** Bob, mode 1. `scripts/run_unattended.sh` ran a 400-component, four-year fixture to `RUN_COMPLETE`. `scripts/test_unattended_parallel.sh` passes: concurrency 4 for prep, posting and extract; all eight view files byte-equal a single-JVM `5v`; a removed range commit makes the driver write `FAILED`, exit non-zero and never write `RUN_COMPLETE`. Views A to G and R now come through the partitioned path (`5w`). **Not done:** enrichment stages 2 and 3 (item D, its generation pass needs owner approval), extract/posting overlap (needs an incremental plan), the full-corpus profile values, and launch. Details in [`SESSION_HANDOFF.md`](SESSION_HANDOFF.md) and [`docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md`](docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md).

**2026-12-15 03:40 AZT — Synthetic full run LIVE (40,000 components, View E in `5v`); Virginia not yet launched.** Generation + investigation session (Bob). View E is committed (`fc2eb3b`) and a `.sha256` read defect in `5v` is fixed (`9fc1386`; `files_read` is now one per year). Fixture run and must-fail pass. Virginia source manifests 349/349 OK. Synthetic inputs (40,000 components, FY2031–FY2040, 3,696,406 financial sources) pass `verify-inputs`; `run_full_corpus.sh` started 03:21:54 AZT from the frozen build `~/workspace/va_fresh_root/builds/9fc1386/`, process group 54270, logs `session-run.tmp/viewE_synth40k_logs/`. First measurement at this scale. **Next session: monitor to completion, then launch Virginia per `data/test_evidence/view_e_launch_20261215/LAUNCH_RECEIPT_DRAFT.md` §6. No Encoding stage has started.** The generating session must not build labels, cases, scorers or learners. See the [top handoff entry](SESSION_HANDOFF.md).


**2026-12-15 00:39 AZT — Owner authorized a full corpus pass for the updated MILM work** (recorded in `docs/VIEW_E_LAUNCH_PLAN.md` §6, removed 2026-12-16 with View E; see the git history). The launch gates still apply: manifest verification, a bounded fixture run with a must-fail case, and the population and synthetic-scale question. Run it in a new session. Nothing has been launched.



**2026-12-15 00:36 AZT — View E implemented (development session).** `view_vendor_year_events.csv` (vendor × Virginia fiscal year, 37 columns) is written by the existing posting-side `5v` pass with in-process controls 1 and 3, a must-fail test and receipt counts. `sbt test`: 436 passed, 0 failed. No fixture or corpus run yet, no new physical pass, nothing authorized to launch. Launch plan, pass-plan entry and one bounded exercise awaiting owner approval: `docs/VIEW_E_LAUNCH_PLAN.md` (removed 2026-12-16 with View E; see the git history).

## Current checkpoint

**2026-12-14 15:30 AZT — Encoding synthetic generator built and run through the engine on a bounded fixture.** Profile `component-variability-v3` (2,000 components, FY2031–FY2040) passed source checks, the expanded-layout engine pass and its controls; v2 output is byte-identical. Generation-session detail is in the closed `docs/restricted/` page, so a blind session must not open it. Not done: View E, a full-scale run, manifest verification of a full corpus. Nothing is authorized to launch. See the [handoff](SESSION_HANDOFF.md) and [data design §8](docs/MILM_ENCODING_DATA_DESIGN.md).

**2026-12-14 10:46 AZT — Substrate exploration closed on existing evidence.** The [close-out](docs/MILM_SUBSTRATE_CLOSEOUT.md) records what the Virginia exploration showed and did not show. It is inconclusive for want of data, and no step beyond it is run. Phase 2 remains open for Encoding. The owner chose instrument ledger plus event sequence as the Encoding input (in session, 2026-12-14); the [Encoding plan](docs/MILM_ENCODING_PLAN.md) lists the decisions needed before any run.


**2026-12-14 10:43 AZT — Bob to conclude the Substrate exploration.** See the [handoff](SESSION_HANDOFF.md) for the existing evidence and limitations. Phase 2 remains open for Encoding.

**2026-12-14 follow-up.** Read [the research argument](docs/PHASE_2_RESEARCH_QUESTION.md) and the [latest handoff for Bob](SESSION_HANDOFF.md) before choosing the next task. The broader question about AI and management judgment is open. Frozen measures still govern the empirical claims.

**2026-12-14 — Phase 2 MILM second opinion.** Bob paused after building the FY2011 cards. The [session handoff](SESSION_HANDOFF.md) records the card interpretation issues and pending owner decisions. The [proposed finish](docs/MILM_STRUCTURAL_LOSS_DESIGN.md#phase-2-finish) keeps both three-leg comparisons, Substrate then Encoding. Phase 2 remains open.

**2026-12-07 — Research runs paused for repository review and onboarding.**
The original and month-end CCP workloads are complete. The
[audit register](docs/VERIFICATION_AUDIT_REGISTER.md#bounded-ccp-results-and-interpretation-december-2026)
holds their findings. Use the [next-session plan](docs/NEXT_SESSION_PLAN.md)
for outstanding work and the [contributor guide](CONTRIBUTOR_ONBOARDING.md)
to orient new contributors. The dated notes below preserve prior checkpoints.
**2026-12-10 — AIM1–5 closed by owner decision; focus moves to MILM.**
See [`docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md) §0. Closure means not
pursued further; evidence states are unchanged. The generator gate and run plan are parked. The test corpus is
real Virginia supplemented by synthetic data. The goal for MILM work is in the top entry of
[`SESSION_HANDOFF.md`](SESSION_HANDOFF.md). CCP results are unchanged and are not tied to AIM runs.



The local MILM platform now supports metric-informed drilldown and Guided
Discovery over the retained CCP fixture. The next platform case is
[metric-informed discipline for revenue, expenditures, and fund balance](docs/AIM_RETAINED_OUTPUTS_ASSESSMENT.md#first-metric-informed-discipline-case).

**2026-12-02 15:59 AZT (UTC−07:00) — MILM mechanism check PASS; new corpus run launched (stamp 20261202_154905).**

**Author: Bob (agent session, Dec 2 2026).**

Last corpus run (`20261202_082648`) validated: all 14-year SJE-balance and ledger-balance controls PASS,
REPORT_COMPLETE confirmed, 13 GB REPORT/ retained. Disk freed (93 GB report_order + 180 GB generations
deleted); 417 GB free. New corpus run started at 15:49 AZT with slots=4, all three optimizations active
(streaming sort overlap, LRU eviction, rowindex BST). Projected ~2h 30m.

MILM first constructed iteration complete. Three Scala objects (`MilmFixture`, `MilmRanker`,
`MilmDrillDown`) + 12 tests (`MilmFixtureSpec`). 310 tests total, 0 failed. Mechanism verified:
ranked metricId switches between OBJ_OVERTIME and OBJ_RETIRE when contributions swap. Detail slice
ties back exactly (BigDecimal) to parent MetricRow.current. 4 training examples all rank correctly.
See `tracks/D-experiment/aim/STATUS.md` and `SESSION_HANDOFF.md` for detail.

**2026-12-02 14:22 AZT (UTC−07:00) — Full corpus run complete (stamp 20261202_082648); performance baseline established; slots=4 ready for next run.**

**Author: Bob (agent session, Dec 2 2026).**

First full 14-year corpus run with VendorMaster_full.csv (77,153 vendors), RFC4180 parser fix, typed instrument schema, and TTL type B completed. All phases done: 14/14 JE gen, 14/14 posting, 14/14 report sort, 3-worker extract/reduce, combine. Total elapsed: ~6h 45m.

**Root cause of elapsed:** `slots=2` (admission reserve defaults) forced ~300 of 405 JVM-active minutes into queue wait. FY03 chain had 160s CPU but waited 117 minutes for a slot. Fixed this session: `job_admission.sh` now defaults `reserve_cpus=0 reserve_mib=0` → `slots=4` on this machine. `run_full_corpus.sh` now auto-derives `reportWorkers` and `reportSortWidth` from admission slots. Next run expected ~2h 30m.

**Performance baseline (CPU totals across 14 years):** prep=14,770s chain=6,258s. Longest single year: FY14 prep+chain=1914s (32m). With 4 slots and optimal scheduling, critical path ≈ 95m + ~58m reporting = ~2h 33m.

**Next session:** implement per-year report-sort streaming (saves ~17m), verify vendor distribution fix reduces extract skew from 79m→~20m, investigate FY13/FY14 prep spill depth. See `SESSION_HANDOFF.md` top entry for ordered plan.

290 Scala tests still pass (unchanged). No regressions.


**2026-12-01 04:51:49 AZT (UTC−07:00) — Session complete: APA parser fix + synthetic data gen; 290 tests pass.**

**Author: Bob (agent session, Dec 1 2026 session 2).**

Three gate items implemented this session against the SYNTHETIC_SOURCE_POPULATIONS_GATE and TYPED_INSTRUMENT_SCHEMA_GATE:

1. **Typed instrument schema** (`standardizeAndSort.scala`).
   `typedFallbackInstId` resolves APA expenditure rows that miss the VendorMaster to deterministic instrument IDs by object class (11→`PB`, 13→`IS`, 14→`IT`, 15→`CA`). `typedFallbackRevInstId` resolves every revenue row that misses the VendorMaster to a stable `RS`-prefixed ID keyed on `agency|sourceKey`. Both wired into `buildExpensePairs` and `buildRevenuePairs`. `UNKNOWN_INST` is now a true last resort, not the default for all non-vendor expense rows and all revenue rows.

2. **Populations A, B and C (synthetic payroll and revenue preparation)** implemented 2026-12-01; implementation detail moved to the restricted archive [`docs/restricted/SESSION_HANDOFF_AIM_GENERATOR_ARCHIVE.md`](docs/restricted/SESSION_HANDOFF_AIM_GENERATOR_ARCHIVE.md) (closed to AIM development sessions).

4. **APA CSV parser fix** (`apaCsv` in `standardizeAndSort.scala`).
   Changed from `CSVFormat.DEFAULT` → `CSVFormat.RFC4180`. Fixes 23M misidentified vendor rows where a comma inside a quoted OBJECT_NAME or FUND_NAME field (e.g. `"LAUNDRY & LINEN SERVICES, NEC"`) shifted VENDOR_NAME and all columns to the right, causing either a schema_width reject or a wrong VendorMaster lookup. `RFC4180` = strict `""` doubling only, no backslash escape. Regression guard added (ApaTtlSpec Test 10).

**Result: 290 tests pass** (262 session-start baseline + 28 new, no regressions).
**Next: Step 5 — full corpus run with VendorMaster_full.csv + typed instruments + revenue TTL.**

Evidence of work: SESSION_HANDOFF.md top entry (11:47 AZT); tracks/D-experiment/aim/STATUS.md top two entries.

**2026-12-01 09:20 AZT (UTC−07:00) — VendorMaster_full.csv built from all 14 years of PO data.**
`VendorMasterBuild.scala` (Scala engine, step `vmb`) streams all 14 PO files
(`VA_opendata_FY20XX.txt`), applies VENDORID shape and VENDORNAME letter guards to
filter data-quality errors (prices/amounts in name/ID fields), and produces
`data/VendorMaster_full.csv`. Full corpus run: **77,153 distinct vendor names**,
13.2M PO rows read, 2,561 collisions (data errors), 7.5 MB — under the 16 MB
bounded snapshot limit. This is the missing side-input that lets `standardizeAndSort`
(`step ttl` / `step 2`) resolve payment `transIPID` from vendor names. Previously
the VendorMaster had only 1,248 fixture entries, causing the vast majority of
payment transactions to land in the zero-vendor group (`UNKNOWN_INST`). Now every
vendor that ever appeared on a PO has a resolvable identity. 262 Scala tests pass
(13 new). Gate: `data/VENDORMASTER_COMPLETE`.

**2026-12-01 09:05 AZT (UTC−07:00) — GAP 2 ADDRESSED: eVA→VA vendor ID crosswalk implemented.**
`EvaCrosswalk.scala` (Scala engine, corpus package) streams all eVA procurement files,
normalizes vendor names (strip legal suffixes INC/LLC/CORP/etc., strip punctuation),
and joins to `VendorMaster.csv` by exact normalized name. Output: `eva_crosswalk.csv`
(eva_id, va_vendor_id, eva_vendor_name, va_vendor_name, match_quality).
Test run against real eVA data (128,170 unique eVA IDs) with the development-fixture
VendorMaster (1,248 entries): 1,462 matched (1.14%). Full match rate requires the
pipeline-generated VendorMaster (98,865 vendors). 25 new tests pass; 249 total.
Gate marker: `data/eva_crosswalk_v1/CROSSWALK_COMPLETE`. Script: `scripts/run_eva_crosswalk.sh`.
See `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md` Gap 2 and TODO.md.

**2026-12-01 08:55 AZT (UTC−07:00) — Zenodo upload running (PID 38800):**
Fixed commit-404 bug (stale pending entry); relaunched. First file uploading (`eva_procurement_2016.csv`, 1 GB).
18 files, ~11.4 GB. Draft record 24709912. Log: `/tmp/zenodo_upload.log`.
Progress: `zenodo_eva_ref_progress.json`. Do NOT publish until all 18 files confirmed (`uploaded` list = 18).
Check: `python3 -c "import json; p=json.load(open('zenodo_eva_ref_progress.json')); print(len(p.get('uploaded',[])), '/ 18')"`
To resume if interrupted: `python3 scripts/upload_eva_reference_zenodo.py --data-root /Users/ktwitchell001/workspace/va_fresh_root`

**2026-12-01 08:48 AZT (UTC−07:00) — GAP 1 CLOSED: reference tables populated.**
Real VA Fund/Object/Program/Source/Agency tables found in `ckb_synthetic_20261115` workspace and copied into `data/` (5,577 rows total). Zenodo upload was 0/18 — the files were already local, not in Zenodo. Next full corpus reporting rerun will carry real dimension names.
Two gaps remain: (2) eVA→VA vendor ID crosswalk missing; (3) three-model experiment not run. See [`docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md`](docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md).

**2026-12-01 08:27 AZT (UTC−07:00) — AIM-v1 engine admission run COMPLETE:**
All 14 financial years (FY31–FY44) and `AimRetentionCheck` CKB gate passed.
375,634 vendors checked, 0 retention-check failures. Build `aim-v1-e4faf2c`,
229 s total wall. `VALIDATION_COMPLETE` at `session-run.tmp/aim_v1_run_20261201/`.
Owner direction: synthetic AIM corpus enhances the Phase 2 foundation; it does not
replace the Virginia corpus. Next: owner decision on how eVA signals connect
to Phase 2 financial outputs for AI training.
See [Track D / AIM](tracks/D-experiment/aim/STATUS.md).

**2026-12-01 Zenodo upload in progress (eVA 2016–2027 + VA reference tables):**
Draft record 24709912 at `https://zenodo.org/uploads/24709912`. Script:
`scripts/upload_eva_reference_zenodo.py`. Progress: `zenodo_eva_ref_progress.json`.
18 files, ~11.4 GB. Upload running in background. Do not publish until
all 18 files are confirmed uploaded (`"uploaded"` list length = 18 in
`zenodo_eva_ref_progress.json`). See TODO.md and SESSION_HANDOFF.md.


**2026-11-30 QILM Phase 2 pilot complete:** `frozen-language-encoder` protocol
ran against 5000 Phase 2 vendor populations (FY2031–FY2035 annual change-step
fixture, `QilmPhase2Fixture`). Native quantity mean: **63.78%**; prose 54.62%;
text_tuple 49.17%. Mechanism thresholds not met (native<75%, advantage 9.17pp vs
10pp threshold). Both ablation checks pass: quantity-disabled −20.5pp, shuffled
−30.5pp. Quantity signal is present on real Phase 2 financial populations;
thresholds fall short. Single Intel Mac replicate; fixture balance and step-window
investigations are open. Evidence at
`data/test_evidence/qilm_phase2_exploration_20261130/`.
See [Track D / AIM](tracks/D-experiment/aim/STATUS.md).

**2026-11-30 Phase 2 measured run v2 complete (replicate 1, Intel Mac):**
FY31–FY44 monthly CCP2 fictional-phase2-v1 workload. All 14 financial years
and 14 report sorts passed rc=0. Joint gate: financial_checks (682s),
reporting 4-worker (931s), connected_checks (13s), immutable input hashes
verified. Total run wall 2611s (43.5m); joint gate wall 1127s (18.8m).
Single replicate — cost cannot be quoted before three. Report outputs at
`session-run.tmp/phase2_measured_v2_20261130/validation/report/`.


**2026-11-29 first measured architecture trajectories (read-only round):** Five
retention configurations ran three request epochs each; all answers match the
reference exactly. Monthly IL overtakes the source-replay wall during the second
request epoch; the annual point pays a build that serves no required answer; the
GL+permutation wall pays the most and cannot serve the catalog from retained
state (measured failure). Tiny-fixture development evidence, not lifecycle
pricing. See [Track D](tracks/D-experiment/STATUS.md). Owner decisions today:
service horizon is the third axis (rising channel, not a bowl); tonight's
Windows full-corpus run establishes a new baseline; Intel Mac reruns later for
publication numbers; back-dated-correction drift is Phase 3.

**2026-11-29 initial four-state/aggregate-DAG rehearsal passed:** Four explicit
retention/query configurations match all 21 reference reports and exact financial
controls. A bounded Scala graph reader/fixture preserves shared intersections
and matched typed/text/prose evidence; ten tests, actual navigation and unchanged
baseline pass. [Track D](tracks/D-experiment/STATUS.md) records commands, budgets,
failures and limits. Lifecycle pricing, learned models and Intel Mac publication
measurements remain open; no full-corpus run is released.

**2026-11-29 annual common-answer recovery probe passed:** Fresh Scala source
replay recovers all 21 monthly reference reports and exact financial controls;
the annual movement-history answer alone fails monthly equivalence.
This is one bounded development batch, not lifecycle pricing. See
[Track D](tracks/D-experiment/STATUS.md) for evidence and the next wall/budget
contract decision. Full-corpus execution remains paused.

**2026-11-29 Phase 2 development opened:** Owner accepted working Q2 and directed
documentation followed by initial bounded tests. Develop/prove configurations on
the larger Windows machine; repeat frozen tests on the Intel Mac for publication
measurements. See [Track D](tracks/D-experiment/STATUS.md) and the
[working contract](tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md).
Initial bounded preflight passed 55 Scala tests, admission/joint-gate tests,
unchanged FY03 smoke and real two-year monthly/annual financial/report flows.
Q2-final and accepted lifecycle cost points remain open; full-corpus execution
is not released by the initial bounded-test step.

**2026-11-17 15:36:37 AZT (UTC−07:00) — Three-worker reporting accepted with documented precision correction.** Codex automated gate: all21 full-record comparisons, original inputs/classes, controls and seven census profiles pass. Worker wave80m37s; preparation740.76s; combination358.55s; report-only correction161.66s. Original failed census and303-share defect preserved. Accepted evidence: data/test_evidence/reporting_three_way_20261117/completion/ACCEPTANCE.md. This is an observational multi-factor engineering comparison; fixed-context future runtime is unmeasured. Allocation/basis feedback remains planned; upload deferred.

Updated 2026-11-17 (Arizona). Start here, then read the relevant track status.
The audit register wins any evidence disagreement.

**Owner direction, 2026-11-28:** After the corpus download is complete and verified, prepare
one Windows full-corpus run for comparison with the retained Intel Mac runs. Use the recorded
FY2003-FY2016 monthly expense+PO configuration where possible, but verify source/input/config
parity before calling the timing matched; the historical manifests omit several identity fields.
This is exploratory, not a replicated cost point or launch admission. See
[Track D](tracks/D-experiment/STATUS.md) and the
[full-corpus checklist](docs/FULL_CORPUS_RUN_CHECKLIST.md).

## Terms used on this path

| Term | Meaning here |
|---|---|
| SJE | Standard Journal Entry: the common record format for accounting lines. A journal group contains debit/credit lines that balance; an individual row need not balance by itself. |
| CKB | Common Key Buffer processing (also called common key buffering): bring sorted input streams together by a shared key and process the current key's records and state together. |
| GL / FY / VA | General ledger / fiscal year / Virginia. |
| CCP / AIM | Cost Curve Point identifiers / AI-model evidence test identifiers; the two workstreams inside Track D. |
| Fixture / lineage | A small declared test dataset / the recorded links from an output back to its source records and rules. |
| Control / Gold | The separately implemented comparison system / verified reference outputs retained for comparison. |

## Earlier checkpoints

**2026-12-03 parallelism finding — chainWidth=lanes required for monthly IL:**
Run `20261203_035700` (PID 7842, TTL type B, `chainWidth=2`, 4 slots) is in progress.
Confirmed: monthly IL posting has **no cross-year dependency** — each year's `post.scala` invocation
is fully independent. `chainWidth=2` unnecessarily serializes years. Fix: auto-set `chainWidth=lanes`
when `periodGranularity=monthly`. Implemented in `run_full_corpus.sh` this session.
Current run is a correctness check for new MILM reporting views, not the measured CCP1 run.
Next run with `chainWidth=4` projected: posting wall ~74 min (longest year FY04), total ~2.5h.
Two queued items: (1) orchestration auto-derive done; (2) `--postGranularity annual` Scala engine
change to avoid SJE regen for annual IL runs — deferred to next session.
Dashboard unified: HTML primary (`corpus_dashboard_html.sh`), terminal headless fallback;
`open_run_windows.sh` auto-detects GUI vs SSH; both committed `841a7a4`.
See `SESSION_HANDOFF.md` for full analysis and `tracks/D-experiment/ccp/STATUS.md` for CCP context.

**2026-11-17 final output audit:** Three reporting workers finished in80m37s.
The303 relationship-share precision correction matches all4756111 baseline
records; all seven corrected census profiles match. Final temporal/master exact
comparisons continue, with guarded evidence capture/local commit queued only
after every proof passes. See Track D. Next planned work: allocation/basis
feedback. No upload/publication or Q2 execution.

**2026-11-17 worker processing finished; precision acceptance check active:**
Three-worker phase80m37s and final collapse finished; independent financial and
synthetic controls pass. Census stopped acceptance on derived relationship-share
precision. Original outputs are preserved. An isolated bounded Scala correction
and exact full-record verification are in progress; see Track D. No accepted
performance ratio, upload/publication or Q2 model execution yet.

**2026-11-17 three-way vendor reporting replacement:** Owner requests three
vendor-ID workers. The single-worker CKB attempt is intentionally stopped and
preserved, without a completed timing claim. Frozen isolated build `e788d67`
passes18 reporting tests. Replacement session69014/driver80675 at
`session-run.tmp/phase2_reporting_three_way_v1` is preparing verified byte ranges,
then launches three2GiB/one-active-processor JVMs. Preparation passed740.76s;
all three reporting JVMs are now verified live (84355/84356/84357).
Full output acceptance and
timings remain pending. See Track D; no upload/publication or Q2 models.

**2026-11-17 improved reporting rerun active:** Baseline results `cd242fc` pushed.
Approved lossless archival and alias removal complete. Frozen isolated CKB build
`224a7c0` runs from18:56Z in session62327 at
`session-run.tmp/phase2_reporting_ckb_v1`, with live dashboard window1532.
17 tests and separate-process controls pass; full equivalence/timings pending.
See Track D. Upload remains deferred; no Q2 model execution.

**2026-11-17 prior run validated:** All14 financial years and completed reporting
passed. Original workflow session84820 exited0; exact28 input paths/counts/hashes,
side inputs/classes, exhaustive Scala controls, census and selected identity/date
semantics verified. [Accepted results](data/test_evidence/phase2_derived_baseline_20261116/full_reporting/ACCEPTANCE.md)
and [measured case conclusion](data/test_evidence/ckb_reporting_transfer_20261117/CONCLUSION.md)
are retained. Reporting extraction4h50m16s; separate reduction32s including startup.
Owner requests results committed/pushed first, then upload-script completion and
improved-architecture rerun. No upload/publication or Q2 models. Older running/
pending checkpoints below are historical. New13-file verified archival is owner
approved for rerun space; only its pilot copy exists, original retained.

**2026-11-17 formally recorded CKB transfer case:** Owner now designates the
ongoing reporting attempt as an observational measured baseline and requests a
matched improved-architecture rerun. The
[study protocol](docs/REPORTING_CKB_TRANSFER_STUDY.md) records the architecture
transfer failure, training-gap hypothesis and alternative explanations. Initial
hash-verified evidence is captured; read-only observer18501 is configured to
capture terminal evidence. This supersedes earlier nonmeasurement intent, not
the frozen live configuration. Final result acceptance remains pending.

**2026-11-17 CKB reporting follow-up:** The owner-directed
[layer plan, section9](docs/STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md#9-reporting-redesign-learned-from-the-current-execution)
now specifies identifier-routed dependent views, shared summarization, bounded
generated records and merge exits, with equivalence and engineering-performance
reruns. Planning only; current reporting continues unchanged. No paper timing
claim or completed implementation.

**2026-11-17 allocation-feedback assessment:** Keep the current reporting
configuration unchanged. Financial controls passed for all 14 years. All 28
reporting sorts passed external row/path/size checks: 286,277,734 rows.
Extraction is live (JVM82547/session84820), dashboard97164 running, confirmed
2026-11-17T12:57:55Z. Input reads and report partials advanced across observations;
this is progress evidence, not completed-row acceptance. Actual storage admission
passed with40GiB reserve intact.
Final reporting acceptance remains pending. Owner explicitly approved verified
lossless archival of89 selected inactive-attempt files; the archive receipt now
contains `ARCHIVE_COMPLETE`. This supersedes the older archival rejection and
pause descriptions below. The [next-phase plan](docs/STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md)
separates reusable core preparation from allocation/analytic iterations and
requires final-rule verification using the newly generated receiver basis.
Three-hour iterations/eight daily cycles are planning assumptions, not timings
of an implemented allocation loop. No live financial changes or AIM execution.

**Owner-authorized reporting restart:** All14 financial years and shared controls
passed, totaling266,319,818 journal rows. Metadata reference-schema repair now
passes74 tests across12 suites in two runs, including the unchanged financial
baseline and raw-to-report fixtures. All financial compiled bytes remain frozen;
only the dimensions adapter differs. Fresh reporting continuation is being
started from successful partitions; no financial replay. Reporting and final
deliverables remain pending. No archival/deletion is authorized by this restart.

**Paused by owner; financial replay passed, reporting not resumed:** All14 years
and shared controls passed:261,529,946 historical +4,789,872 wholly generated =
266,319,818 journal rows. Driver then failed in dimensions on historical5-column/
generated3-column fund headers. The tested metadata repair is now applied to
production source;46 tests across6 suites passed. Changes are uncommitted; no
financial/test JVM remains live at the diagnostic check. Further baseline checks,
reporting, result review and final deliverables remain pending. Proposed archival
was rejected by automatic approval review; no attempt files were archived/deleted.
This supersedes the active-worker and unapplied-patch checkpoints below.

**Twelve years accepted; final two active:** FY03–FY14 passed native and combined
GL/row/observer controls. FY15/FY16 now run as two verified live JVMs in the same
session11522/group42994. Final-wave admission:210,080,804KiB free,
90,225,074KiB worker reservation plus40GiB reserve. Metadata repair remains
isolated/unapplied; apply/test it only after all financial workers and shared
controls finish, then use the prepared fresh reporting continuation. Full
financial/report acceptance and final deliverables remain pending.

**Full-run continuation:** FY04 and FY05 financial controls have passed; FY03/06
still posting. Metadata preflight found historical fund references have5 columns
but generated have3; current dimensions code would reject them. A prefix-schema
repair and regression pass3 tests in an isolated build only. Frozen production
classes remain unchanged. Apply/check this metadata-only patch after financial
processing, then continue reporting; full acceptance remains pending.

**Full fused replay active:** Frozen financial build `a0dae7c`, driver/evidence
checkpoint `da99dfe`; session11522, root `session-run.tmp/phase2_fused_baseline_v1`.
Four live FY03–FY06 workers confirmed in process group42994; wave reserve
116,415,527KiB with315,384,272KiB free and40GiB reserve. Dashboard window504 now
selects this full run. Full financial/report acceptance and validated-results
commit/Zenodo script remain pending; no publication/Q2/cost-point claim.

**Real fused FY03 admission passed:** `a0dae7c`, v3/session11936 exit0. Exact
native and combined GL controls pass; 13,850,802 journal rows observed once by
posting/GL/permutation; 1,105,396 ledger rows. Peak RSS709,038,080 bytes within
the declared2GiB heap profile. Full14-year bounded replay/reporting is next;
no full-population acceptance or cost-point claim yet.

**Corrected fused FY03 admission restarted:** Frozen `a0dae7c`, execution
session 11936, root `session-run.tmp/phase2_fused_admission_v3`. Starting resource
gate passed; source processing active and live dashboard switched to v3. Strict
native GL, combined controls and resource acceptance remain pending. This
supersedes the active-run descriptions below; no full-year or speedup claim.

**Hot-path fix ready for restart:** First fused admission deliberately stopped
after stack samples identified repeated date-parse exceptions. Equivalent ISO
dispatch and bounded date/period memoization pass 47 tests. Restart real FY03
from a new frozen build; no full financial/resource acceptance yet. No cost claim.

**Real fused FY03 admission active, 2026-11-16 21:40 AZT:** Frozen `f53ac26`,
session 37834, `session-run.tmp/phase2_fused_admission_v1`. Input hash/AC/resource
checks pass; source ingestion is active with native controls and pre-sort paired
normalization. Live dashboard selects this profile. One year only; full financial
controls, resource acceptance, multi-worker/full corpus and reporting still pending.

**Fused financial fixture verified:** 45 focused/baseline tests pass. The complete
bounded source/sort/post/GL/permutation workflow and native/combined controls are
implemented. Real FY03 memory/scratch/control admission is next, followed by full
generation proof with bounded scheduling and reporting. No cost-curve claim.

**Owner requests reorganization now:** Large v2 replay stopped deliberately before
completion. Work proves synthetic generation, not Paper 1 cost curves. Bounded
implementation/verification of the fused TTL/ARE/shared-sort/posting topology is
now the priority; see Track D and `docs/PHASE_TWO_FUSED_PROCESS_CONTRACT.md`.
Preserve independent baseline profile and interrupted evidence. No large run active.

**Fresh corrected replay active, 2026-11-16 20:55 AZT:** Full v2 attempt runs
from committed `465fe21` at `session-run.tmp/phase2_derived_baseline_v2`, beginning
fresh FY03 raw transformation. Frozen hashes/AC/300-GiB starting gate pass
(~326 GiB free). Unified detailed dashboard is open and selects v2 through
`session-run.tmp/phase2_derived_baseline.current`. Full controls/report acceptance
pending. Owner has resumed the application's persistent goal; autonomous agent
follow-through and the financial driver are both active.

**Corrected replay preparation, 2026-11-16 evening AZT:** First attempt stopped
at SY01 posting: the Bash handoff omitted `--seedFromCommitted`, so its isolated
posting generation received no merged journals. No final financial/report claim.
The orchestration-only fix passes an actual Bash-to-Scala handoff test and all
23 baseline/integrated Scala tests. Owner resumed work after pausing. Fresh
attempt `phase2_derived_baseline_v2` is next; preserve v1 failure/normalization
evidence. The unified dashboard now uses historical/generated/combined rows and
Pay JEs, PO JEs, Merge, ID/Date, Post, GL Bal and Permute columns.

**Post-reboot replay started, 2026-11-16 15:26 AZT:** Prepared `3f2e3ab`
driver is active at `session-run.tmp/phase2_derived_baseline_v1`, beginning
historical FY03 transformation. Frozen input hashes, AC and starting disk gate
pass (~346 GiB free); process/storage monitoring and stage reserves enabled.
Full validation remains pending. Track D records startup details; reboot-wait
instructions below are superseded by this launch.

**Latest owner sequence — preparation, commit, reboot, full raw replay:** Finish
integration preparation and its bounded checks, commit that preparation, then
leave large execution stopped for owner reboot. After reboot run one fresh
historical-plus-wholly-generated transformation/posting/reporting baseline;
validate and commit final results separately. Create the Zenodo upload script
after validation. No Q2 model evaluation. The
[derived baseline contract](docs/PHASE_TWO_DERIVED_BASELINE_CONTRACT.md) supersedes
the pre-commit-run and simple-append arithmetic below: reused financial copies
replace historical attribution rather than add activity. Conditional expected
journal rows: 266,319,818; ledger/report row counts await actual posting.

Owner-authorized prior derived-corpus retirement completed. Raw VA originals,
v6 inputs, prior GL/control summaries and successful historical reports remain.
Report paths resolve through a preserved alias into
`session-run.tmp/retained_phase1_evidence_v1`. About 347 GiB free at the resumed
check. Integration preparation now passes 25 focused tests and the unchanged
22-test baseline, including a fresh raw-to-sequential-reporting fixture.
[Preparation receipt](data/test_evidence/phase2_derived_preparation_20261116/README.md)
contains resume instructions. Full admission/validation awaits reboot; no large
run started.

**Scope correction — combined-corpus validation pending:** Owner clarifies that
the pre-commit full run must include retained historical data plus the new synthetic
population. V6 validated only the synthetic addition. Its controls remain valid,
but it does not satisfy the combined run. Retained historical reporting input is
273,380,488 rows; v6 adds 6,988,627: expected combined financial reporting input
280,369,115 rows before identity/calendar integration adjustments. These include
journal and ledger records, not independent source transactions. Keep package
uncommitted; combined contract, storage admission, execution and interpretation
remain pending. The 26.37-GiB next-pass estimate below applies only to v6 alone.

**Phase 2 v6 completed, 2026-11-16 — ready for owner validation:** Full
10,000-component/SY01–SY14 corpus generated; one uninterrupted financial/report
workflow passed: 2,444,027 sources, 4,888,054 SJEs, 6,988,627 reporting financial
rows, zero reconciliation failures. Read-only audit confirms all 49,091 reused
classifications and supplier recurrence. Fifteen frozen source/identity tests and
two post-audit tests pass. [Full receipt](data/test_evidence/phase2_generation_20261116/full_v6/README.md),
[Paper 3 addition](docs/tds-evidence/phase2-generation-paper3/README.md).
73.16 GiB free; a comparable next pass fits with margin and the 40-GiB reserve.
No Q2 models, old reporting repeat, retained-corpus deletion or Paper 1/2 edits.
Historical launch/discussion checkpoints below are superseded by this receipt.

**Phase 2 autonomous preparation resumed, 2026-11-16:** The owner-approved
[execution plan](docs/PHASE_TWO_EXECUTION_PLAN.md#active-revision--autonomous-execution-resumed)
now covers two synthetic actor classes, a separately versioned Phase 1 identity
upgrade, SY dates, bounded operating/treasury sources, combined admission, full
generation and one new financial/report pass. The opaque identity registry and
bounded tests are complete; combined/full acceptance remains pending. Historical
reporting is preserved. No Q2 model evaluation or Paper 1/2 edits.

**Q2 preparation, 2026-11-16:** The working design is a complete fictional
Phase 2 corpus, calibrated using the reporting evidence and inspected before
experimental freeze. [AIM corpus requirements](docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md)
cover disconnected component/process records, later completion of tentative
outputs, and future-reference forecasting/risk. Phase 1 paper edits proceed in
separate sessions. These requirements are design_only; no new corpus/model run.

**2026-11-16 04:46 AZT — completed:** Full FY03–FY16 sorted/sequential reporting
for retained Run 1 finished with rc=0; all checks pass for 273,380,488 financial
rows. [Receipt](data/test_evidence/report_sorted_v3_20261116/README.md).
Further independent executions and OneDrive archival have not started. This
supersedes the active/pending reporting entries below; no new cost-point claim.

**2026-11-16 01:12 AZT:** All FY03–FY16 reporting sorts passed: 28 files,
273,380,488 rows, 94,710,620,118 bytes. Full-corpus sequential expanded reporting
is now active under `session-run.tmp/report_sorted_v3_20261115/reboot_attempt/`
(driver 1984). FY2012 admission checks passed. Corpus report/reduction/controls
remain pending; sleep-interrupted exploratory timing, not a clean replicate.

**Post-reboot restart:** owner requested corpus continuation. Detached sorted/
sequential reporting driver 1984 runs the FY2012 control gate, then automatically
FY03–FY16 reporting from retained Run 1 financial outputs. 18 verification tests
pass. Live root: `session-run.tmp/report_sorted_v3_20261115/reboot_attempt/`.
Caffeinate and 20-GiB scratch stop enabled; AC attached. Completion pending;
the historical queue below remains stopped and is not the active driver.

**Running 2026-11-15 13:53 AZT:** Three admitted synthetic-reference v2 executions
with expanded reports are active on frozen b540e5e, caffeinate and monitored
scratch. [Track D](tracks/D-experiment/STATUS.md) has the root/status pointers and
source-policy/quote-boundary fixes. Historical VA results remain separate. Planned
OneDrive archival waits for successful evaluation of all three; nothing copied yet.

**Autonomous synthetic-reference preparation, 2026-11-15:** The downloaded VA
corpus results are already complete and retained for their frozen scope. Owner
authorized three new synthetic-reference executions with expanded reporting,
evaluation and verified OneDrive archival, including a new preparation path to
avoid the excluded older assignments. New bounded preparation and actual connected
report controls pass; FY2012 current-policy time/scratch admission is running.
See [Track D](tracks/D-experiment/STATUS.md) and the
[v2 contract](docs/SYNTHETIC_REFERENCE_CORPUS_V2_CONTRACT.md). Full queue admission
is pending; this is not the wider component generator or a new cost-point claim.

**Latest bounded continuation:** lineage-v2 verifies exact source/document/rule
provenance on the FY2003/04 pilot, with unchanged ledger/GL and 48 passing tests.
[Receipt](data/test_evidence/component_pilot_0304_20261115/README.md#lineage-v2-continuation-after-consolidation-2026-11-15).
Corpus-scale generation and VA financial anchors remain open; no new cost point.

**Prior pilot checkpoint: `213b20f`.** The bounded FY2003–FY2004 synthetic component
pilot completed generation, sorted assignment, posting and expanded reporting.
[Evidence and limits](data/test_evidence/component_pilot_0304_20261115/README.md):
32 baseline tests and four generator tests passed; 30 financial events produced
60 SJE rows in balanced journal groups. At that v1 checkpoint, source/rule lineage
was partial; the bounded v2 checks above subsequently passed. VA anchors remained
unverified, and scale/AI effectiveness untested. This is fixture evidence, not a cost point.

Initial Track D consolidation: `ddde891` ([receipt](docs/archive/consolidation_2026-11-15/README.md)).
The broader collaborator review/path reorganization is recorded in its
[review receipt](docs/COLLABORATOR_REVIEW_2026-11-15.md) and [document map](docs/README.md). Those infrastructure commits made no engine changes or
workload executions; subsequent probes are recorded below. The older assignment producer and its launcher
edits remain uncommitted and excluded.

## Current direction

The zero key is a placeholder for records without a resolved vendor identity;
many such records can form one large reporting group. Bounded probes measured
reporting practicality for that group. Conditional zero-only runtime is hours,
with strong distinct-key sensitivity. See
[receipt](data/test_evidence/component_pilot_0304_20261115/zero_key_projection/README.md).
A representative current-year profile of zero rows/keys/bytes is required before
full-corpus admission; spill capability alone is insufficient.

Next test preparation: FY2012 General Fund facts and closing-balance bridge
verified, with three offline checks passing; proposed scale ladder is not yet run.
See [Track D](tracks/D-experiment/STATUS.md) for its implementation/admission gates.
Latest tested implementation `5e44a8e` is pushed. Active processing stays local;
OneDrive is only a potential verified post-success archive.

- Phase 1: direct VA corpus; revise Papers 1/2 from results independently.
- Phase 2: vendor-centered synthetic work, likely Papers 3/4 on improved cost
  curves and AI models. Use the [strategy](docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md)
  and [generation design](docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md). Further
  versioned design/inspection may precede formal corpus/protocol freeze.
- Phase 3: broader CKB topology, tentative allocations through reclass. These
  engine demonstrations are not prerequisites for current generation.
- Paper editing: use the [member handoff](tracks/D-experiment/MEMBER_REPO_EDITING_PLAN_2026-11-14.md)
  in separate writing sessions, including introductions at phase boundaries.
  Private sources remain in the member repository; owner review precedes circulation.

## Primary experiment and supporting material

| Path | Role | Start page |
|---|---|---|
| **D — primary experiment** | Shared design, synthetic inputs, papers and Control comparison | [D status](tracks/D-experiment/STATUS.md) |
| D / **CCP** (formerly B1) | Cost and capability measurements | [CCP status](tracks/D-experiment/ccp/STATUS.md) |
| D / **AIM** (formerly B2) | AI tests and reusable financial exploration | [AIM status](tracks/D-experiment/aim/STATUS.md) |
| A — conclusion material | External private insurer work; qualified results may inform the paper's conclusion | No local execution/status page |
| C — footnote candidate | Berka exploratory record, outside the active experiment | [Historical C status](tracks/C-berka/STATUS.md) |

Owner direction, 2026-11-15. This reorganizes ongoing work; it does not close
unfinished CCP/AIM tasks or claim Track A corroboration. Former B1/B2 and
`D-control` labels are historical; current links use the canonical Track D paths.
Evidence locations and protocol IDs remain stable.
The [contributor guide](CONTRIBUTOR_ONBOARDING.md) provides a bounded reading path;
the [catalog](docs/DOCUMENT_CATALOG.md) helps find a particular document.

## Session entry points and safeguards

[TODO.md](TODO.md) holds open actions; [SESSION_HANDOFF.md](SESSION_HANDOFF.md)
is the dated log. [Audit register](docs/VERIFICATION_AUDIT_REGISTER.md) holds
claim evidence; [CURRENT_RESULTS.md](docs/CURRENT_RESULTS.md) is a dated results
summary, not a replacement for newer receipts. Read [AGENTS.md](AGENTS.md) before
editing: Scala financial engine, Bash orchestration, Python only with owner approval.
Update the working track status and add a short handoff before ending a session.
Read only relevant documents; control access follows Track D's digest procedure.

Baseline tag `companion-measured-baseline-20261111` identifies `c3667e4`.
[Baseline/exposure record](docs/COMPANION_BASELINE_RECORD_2026-11-12.md) preserves
comparison limits. The three expanded Monthly executions are repeated measurements
at one point, not new cost points. Their generated datasets were retired by owner
on 2026-11-15; evidence/logs/Gold retained ([receipt](data/test_evidence/corpus_cleanup_20261115/README.txt)).
452 GiB free was a historical receipt, not current admission evidence.

Work proceeds on `main`; old branches are history. Graph names remain Events,
Annual, Monthly, Cubes, Posted, Permuted; process names Posted GL, Ledger, Views,
Revaluation, Allocation. CCP tags remain lookup aliases.

Prior status and superseded sequencing are [preserved unchanged](docs/archive/consolidation_2026-11-15/STATUS.md).
