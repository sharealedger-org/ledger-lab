# MILM Encoding test: data environment design

**2026-12-14 11:17:18 AZT (clock read) · Bob (agent session) · DATA DESIGN SESSION. Not a development session.**
**Plan only. No run, launch, Scala change, Python or new physical pass is authorized by this page.**

**Session type (AIM Blindness Rule).** The owner approved this as a data design session and allowed broader reading. This session read `docs/AIM_RUN_PLAN.md`, `docs/AIM_GENERATOR_V3_GATE.md` (lines 1 to 120), `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md` and grep output from `docs/restricted/`. It is therefore a **generation and investigation session**. It must not build Encoding labels, planted cases, scorers or learners. **This page is deliberately written without planted-mechanism detail** (effect sizes, pair rules, wording groups, exit classes) so that the later MILM design session can read it and stay blind. Anything it states about planted cases is limited to *whether the corpus carries them and how they are kept separate*.

The MILM design session reads this page, the [Encoding plan](MILM_ENCODING_PLAN.md) and [`AIM_VIEW_CONTRACT.md`](AIM_VIEW_CONTRACT.md). It does not open the closed files named in AGENTS.md.

## 1. What the Encoding test needs from the data

Encoding holds the evidence fixed and varies how it is written: prose (P), labelled tuples with numbers as text (T), native typed quantities (N), and a number shuffle at test time (Q). The owner's direction on 2026-12-14 is straight questions, not broad sets, and **new outputs built for this test, not the December 9 or Gold outputs**. The goal is to keep the substrate difficulties out of this experiment.

The requirements that follow come from that, from the Substrate close-out and from the December 9 findings.

| # | Requirement | Why |
|---|---|---|
| R1 | **Evidence carries the chosen substrate**: instrument ledger plus event-level history, both as committed outputs of the same run. | Owner choice, 2026-12-14. |
| R2 | **Event history must come from the engine's event stream**, as a Scala view, not recomputed in Python. | The December 9 "event-sequence" features were computed by Python from instrument-ledger rows and a view. That mixed substrate and feature engineering. AGENTS.md puts financial aggregation in Scala. |
| R3 | **Current identity.** Instrument ids must come from the current vendor master (`VendorMaster_full.csv`, 77,153 rows). | Gold predates it. FY03 has 2,210 distinct instruments in Gold and 21,669 now. Gold ids would fail to match current ones. |
| R4 | **One run, one manifest.** Inputs, ledgers, views and the text and typed records all trace to one run with recorded hashes. | Removes the cross-run joins that made the December 9 evidence hard to reason about. |
| R5 | **The same rows for every arm.** P, T, N and Q render from the same view row. | Encoding holds evidence constant by construction. |
| R6 | **A learnable, answerable question.** A fixed yes-or-no outcome per entity that the data supports, with enough positives and enough rows for the models to learn. | Earlier language-model pilots did not learn (§4). An unlearnable run is inconclusive, not a null. |
| R7 | **Real and synthetic kept apart in provenance**, per AGENTS.md. Virginia gives realism and prevalence. The synthetic supplement gives cases with known ground truth. Synthetic results are never reported as findings about real vendors. | AGENTS.md test-corpus rule. |
| R8 | **Truth stays out of the learners.** Truth sidecars live under `private/` and are read only by an evaluation step after predictions are frozen and hash-checked. | AIM Blindness Rule. |
| R9 | **A held-out window and a vendor-level split.** All of a vendor's years sit on one side of every split. The held-out years are touched once, after the arms and thresholds are frozen. | §8.1 and the existing split practice. |
| R10 | **No new physical pass beyond what is approved.** | AGENTS.md launch gate. |

## 2. What exists, checked this session

| Item | State | Evidence |
|---|---|---|
| Raw Virginia expenditures, revenues and budgets, FY2003 to FY2016 | **Present**, 14 years | `~/workspace/va_fresh_root/VARawFiles`. Year folders and `Budget FY20xx.csv` listed. |
| Raw Virginia PO files | **Present but uneven.** FY2004 and FY2005 are near-empty stubs. FY2009 is empty. FY2010 to FY2013 hold 1.5 to 1.7 million records each. | `VAPOData/po_attributes_by_year_summary.txt` and file sizes. |
| eVA PO download, 2016 to 2027 | **Present**, about 11.4 GB. Real ordering dates, receiving dates and amendment signal. | `VAPOData/eVA_opendata/` |
| Vendor master | **Present**, 77,153 rows | `data/VendorMaster_full.csv` |
| Reference tables (agency, fund, object, program, source) | **Present** | `data/aRef*CSV.txt` |
| Engine and views | `CKBViews` writes four views. **Views E, F and G (vendor-year events, agency-year events, agency-class-year mix) are declared in the view contract and named in a code comment as "PLANNED, NOT IMPLEMENTED".** | `CKBViews.scala` header, lines 100 to 113. Grep finds `view_vendor_year_events` only in that comment. |
| Synthetic generator for the learner-facing corpus | **Implemented 2026-12-14 as a bounded-fixture profile** (`component-variability-v3`, `AimStructureV3.scala`). Verified on the fixture only: v2 output byte-identical, v3 deterministic, annual envelope exact, source checks pass. **No posting run, no full-scale run.** Mechanism detail is in `docs/restricted/`, closed to development sessions. | `docs/restricted/GENERATOR_V3_ENCODING_20261214.md` (closed); `data/test_evidence/generator_v3_fixture_20261214/` |
| Synthetic manifests | **Unverified.** | AGENTS.md still requires verification before any synthetic result is reported. |
| Earlier synthetic runs | **Deleted this session** at the owner's direction (see §7). Small receipts were retained earlier in `data/test_evidence/synthetic_run_receipts_20261210/`. | That README. |

**Consequence.** A new run with the substrate the owner chose needs two pieces of Scala that do not exist yet: the events view (R2) and, if the synthetic supplement is wanted, a generator profile for it. Neither can be built in a session that has read the closed files. They belong to a development session that has not.

## 3. Recommended data environment

I recommend a **two-population corpus**, with the two kept separate in provenance (R7), built in one verified run.

### 3.1 Population A: real Virginia, regenerated

- **Years:** FY2003 to FY2016, through the same engine path as the full corpus (`run_full_corpus.sh`, monthly granularity).
- **Identity:** current vendor master, so instrument ids match what the Substrate exploration used (R3).
- **Views:** the existing four, plus the events view (View E) once implemented. Views are accumulated in the existing posting-side `5v` pass (view contract §3). Learners read only these bounded views and committed ledgers.
- **Why regenerate:** Gold was built before the vendor master was in the engine. Using the same engine configuration as the Substrate exploration (`explore_run.sh` legacy arm) removes that difference.
- **Limits that remain and must be stated:** FY2004, FY2005 and FY2009 PO data are stubs or empty, so any task built on PO history is observable only in FY2006 to FY2008 and FY2010 to FY2016. Revenue cells hold one instrument each in the exploration, so they carry no instrument-level structure.

### 3.2 Population B: synthetic supplement

- **Role:** the only source of cases with known ground truth. It lets the Encoding test show whether a model follows the numbers or follows wording, which Virginia alone cannot show (no outcome in Virginia is tied to wording).
- **Why it matters for this test:** without it the wording question reduces to the Q shuffle and the label-meaning pilot from 2026-11-13.
- **Kept separate:** its own namespace, its own manifest, no population label in any learner-facing view unless the owner approves one in writing for a named purpose (view contract §5).
- **Truth:** sidecars under `private/` only. A **different session from the learner builder** decides evaluation membership and hands over only identifiers.
- **Scale:** the owner has said a full corpus run with synthetics is acceptable. The only measured scale points are in the parked run plan: a 10,000-component synthetic run (about 18 min corpus phase), a 40,000-component rehearsal (57 min, 154 GB, of which 91 GB was reporting) and the Virginia full corpus (224 million records, a full run of about 2 to 3 hours with the `5v` pass about 26 to 34 minutes). **These are the old pure-synthetic figures and the run plan marks them stale.** I do not use them for sizing. They must be re-measured on a bounded fixture.
- **What has to be built first:** the generator profile and a bounded fixture with positive and must-fail cases. That is development work for a session that has not read the closed files.

### 3.3 What I recommend not doing

- **Do not reuse Gold or the December 9 feature tables as inputs.** Owner direction. They stay as history.
- **Do not make revenue a task.** It has no instrument-level structure at the present key.
- **Do not size the run from the parked plan.**
- **Do not add a physical pass to compute event history.** Use the existing `5v` pass (R10).

## 4. The task and what it can show

**Primary task: vendor survival.** Will this vendor have activity next fiscal year, yes or no? It is a fixed question, which matches the owner's "straight questions" direction. It is a measurement instrument for whether the information survived encoding. It is not a model of management queries.

**What the data must support:**
- **Enough rows.** The December 9 panel had 151,872 vendor-years (71,220 train, 52,448 test). A fresh run should land near that for Virginia. The small-model arms use bounded samples, sized from a measured step time and not set by taste.
- **Enough positives.** Survival was about 67% in the December 9 test window, so the labels are not rare. The balance target is a decision for the MILM design session.
- **Observable outcomes only.** The outcome year must lie inside the corpus. The last complete year is FY2016, so FY2016 vendors cannot be scored and must be censored, not counted as churned. An earlier AIM3 result failed for exactly that reason and is marked contradicted in the record.
- **Learnability check before any claim.** Each arm must beat the majority-class baseline on a training-window-only fixture. The December 9 language-model pilots (Qwen3-0.6B, 1,200 rows, one epoch) did not learn the forecast task and took about 8,000 seconds. An arm that does not learn is reported as inconclusive, not as a null.

**What the task cannot show.** It does not show that any encoding helps management decide. It shows only whether the evidence survived each encoding well enough to answer one question.

## 5. Views the MILM session must specify

The events view is already declared in [`AIM_VIEW_CONTRACT.md`](AIM_VIEW_CONTRACT.md) §6.1: a vendor by fiscal-year row with a compact column set (about twelve columns, sized so a tuple record fits about 64 tokens) and a wide set of monthly counts and amounts. The contract's rules apply unchanged: Virginia fiscal year, raw amounts, task-agnostic columns, no truth fields, no arrival-delay column. Its controls (§7) must all pass.

Open points for the MILM design session, which I could not settle from the allowed files:
1. **Whether the compact set is the right "event sequence".** It holds counts, dispersion, active months and prior-year values. It is a summary of the sequence, not the sequence itself. That is the sense in which December 9's "event features" were not event-level. If the owner wants event-level records, that is a **new physical pass over the merged SJE** and needs approval first.
2. **Cell-level features.** The Substrate work used GL-cell structure (instrument counts, offsetting activity). The view contract §9 lists these as draft, not approved or implemented. Whether the Encoding test needs them is a design question.
3. **Which learner family goes with which arm.** The Encoding comparison confounds encoding with learner if N is a tree model and P and T are language models. The result then applies to the combination (Codex note, §8.9.2).

## 6. Order of work and critical path

| Step | Work | Who | Waits for | New physical pass |
|---|---|---|---|---|
| 1 | Owner reviews this page and the Encoding plan | Owner | | No |
| 2 | **MILM design session** specifies the Encoding test on this data: arms, split, thresholds, learner families, what the views must carry | A session that has **not** read the closed files | Step 1 | No |
| 3 | Implement View E (and F, G only if the design session asks) in `CKBViews` with its controls and a must-fail case | Development session | Step 2 | No (existing `5v` pass) |
| 4 | Generator profile for the synthetic supplement, with a bounded fixture | Generation session, separated from step 2 | Step 2 | No |
| 5 | Manifest verification, pass-plan comparison and a bounded fixture run that exercises the real orchestration branches, including a case that must fail | Investigation session | Steps 3 and 4 | No |
| 6 | Launch receipt, then the full run | Owner approves | Step 5 | Compared with the pass plan first |
| 7 | Encoding stages 1 to 6 | MILM session | Step 6 | No |

**Critical path:** steps 2, 3 and 5 in order. **Steps 3 and 4 do not wait for each other** and can run in separate sessions at the same time. The full run is the long step. At the Virginia scale the engine and `5v` pass take hours. This is a hypothesis until measured on the new fixture.

**Serialization justification:** steps 2 to 3 are a data dependency (the views cannot be coded until the design session says what they carry). Step 5 is a launch gate required by AGENTS.md. No single-worker fan-in is added.

## 7. Disk, done this session

**2026-12-14 11:10 to 11:13 AZT.** Free space on `/System/Volumes/Data` rose from 149 GiB to **448 GiB**. Deleted, at the owner's instruction ("you can delete the files from disk"), all under `session-run.tmp/`:

- `paper1-monthly-40000-20261205` (154 GB), `full-synthetic-expanded-20261205` (35 GB), `ccp-aim-bounded-inputs-20261206` (35 GB), `phase2_measured_v2_20261130` (17 GB), `qilm_monthly_engineering_20261130` (8.5 GB), `phase2_measured_20261130` (4 GB), and `explore/fy1012_legacy` (45 GB).

Before deleting I listed the top level of five of them and read two small status files from the CCP run; I read no corpus data. Their receipts (RUN_SUMMARY, totals, manifests, hashes) had been copied to `data/test_evidence/synthetic_run_receipts_20261210/` earlier; I confirmed that directory holds all six run names. **Not preserved:** the generated corpus data, ledgers and views of those runs. The Substrate exploration's event-grain and ledger-grain score reports are kept. The FY2011 ranking-read deck is kept. The FY03 agency slice (4.1 GB) is kept.

**Not deleted:** the Virginia raw sources (37 GB), `~/workspace/va_fresh_root/output_full` (empty), `~/workspace/va_control_root` (26 GB, not inspected), Gold (5.2 GB), the Python environment (2.2 GB).

## 8. Owner decisions and open items

**Owner decisions, 2026-12-14 11:35 AZT (recorded by Bob):**

1. **Two populations: decided.** Use both the Virginia corpus and the synthetic supplement. Keep them separate in provenance.
2. **Event files: decided in principle.** If synthetics are generated, that run is a posting run, so the event files are produced in that CKB. This is not a new pass added to an existing run. The pass plan must still record the event output, its producer, key order and commit point before launch.
3. **Generator: conditional.** Built "if needed". The owner has not said it is needed. A separate generation session decides and builds it.
4. **Synthetic manifests:** still unverified. Verification stays a required step before launch (AGENTS.md).
5. **`va_control_root` (26 GB): left alone.** The owner does not know what it holds, and disk is sufficient (448 GiB free). Not inspected, not cleared.

**Still open:** whether the Virginia side also writes event files in its regenerated posting run (a Virginia posting run is implied by "new outputs", but the owner has not said so for events), and whether the synthetic generator is needed at all.

**Generation session, 2026-12-14 13:24 AZT (Bob).** The owner made this a generation session. The synthetic generator (open item 3) is **built and verified on a bounded fixture**. It is not yet run through the engine, and nothing about its scale is decided. The session has read the closed files, so it is a generation and investigation session and must not build labels, cases or learners. The details live only in the restricted page above. Still open: manifest verification of a full corpus, the engine pass on the fixture, View E, and scale.

**Engine pass on the fixture, 2026-12-14 15:11 AZT (Bob).** The bounded v3 fixture (2,000 components, FY2031 to FY2040) went through the expanded-layout engine (prep, posting, cross-year views). Input verification, the source-pair control, the annual envelopes and the vendor-year view's active-vendor counts all pass. The planted pre-exit signal survives posting in an event-count column of the existing vendor-year view and moves annual amounts far less than counts. Mechanism detail stays in the restricted page. **Still not done:** View E (no event-level file exists yet), a full-scale run, manifest verification of a full corpus.

**Development session, 2026-12-15 00:36 AZT (Bob).** View E (§6.1 of the view contract) is **implemented** in the posting-side `5v` pass with in-process controls 1 and 3, a must-fail test and receipt counts. `sbt test`: 436 passed, 0 failed. It has not run on any fixture or corpus output. This was a development session. It opened no closed file; one grep printed a single mechanism-free line from the restricted page, disclosed in the launch plan. Launch plan, pass-plan entry, open design points and the one proposed bounded exercise (needs your approval) were in `VIEW_E_LAUNCH_PLAN.md` (removed 2026-12-16 with View E). Step 3 of §6 is done in code. Steps 5 and 6 are still open. **Still not done:** a bounded fixture run of E, manifest verification of a full corpus, a full-scale run.
