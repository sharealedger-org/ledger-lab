# Enriched Virginia full-corpus plan (Phase 3 preparation)

**2026-12-15 09:20 AZT (clock read at 08:54, plan written after) · Bob (agent session) · Mode 1 (Build) session · Plan only. No run, launch, Scala change, Python or new physical pass is authorized by this page.**

This session read generator-side documents (see the handoff entry), so it is a mode 1 session. It must not build labels, cases, scorers or learners (AGENTS.md, AIM Blindness Rule). This page states design intent and controls, not planted mechanisms, so a mode 2 session may read it.

## 1. Purpose and scope

Phase 3 needs one larger, more varied corpus for MILM work. This plan takes the changes made for the CCP runs and makes them permanent for that corpus. The December 2026 Substrate exploration is the worked example of what the old data could not support. It is not a thing to redo.

- **CCP cost-curve runs are closed.** They are the final period-over-period CCP evidence and are not changed by this plan. Earlier Virginia runs are retained history, and their risk here is low.
- **The November runs are not a model.** Nothing here is sized or timed from them.
- **The target flow is the 2026-12-06 monthly partitioned run**, in its corrected form. The recorded 12-06 status is `failed reporting rc=143`, after which the owner stopped serial reporting and a continuation recovered eight retained partitions with four lanes. This plan makes that recovered flow the normal launch path, not a recovery step.

## 2. Corpus model (owner decision, 2026-12-15; text in AGENTS.md)

One corpus, **enriched Virginia**:

| Part | Treatment |
|---|---|
| Original rows with a real party (vendor payments, POs) | Enter the engine unchanged. No offsets, no replacement. |
| Original rows with no real party (payroll, tax, deed revenue, which collapse to `0000000000`) | Do **not** enter the engine. Carried in a **replacement audit file** and replaced by generated rows with stable generated identities. |
| Generated rows | Positive and negative, balanced SJE. Flagged. Each carries its audit-row key, generating rule and seed. No volume cap (about 130 million total against about 100 million Virginia is acceptable). |
| Ties | The roll-up and control sources already chosen in the repository. No change. |

Why replace and not offset the no-party rows: offsetting would double the largest group and keep it on a single IPID. Hashed generated identities spread across partitions, which restores the parallelism AGENTS.md requires.

## 3. Replacement audit file contract

One row per replaced original row:

- source file and row identity, and a hash (or copy) of the full original row;
- original amount and key fields;
- replacement instrument ids and amounts, generating rule and seed.

Each generated SJE carries the audit-row key. Controls, run in Scala:

1. **Sum control:** replacements per original row sum to the original amount; totals by agency, object, source and month equal the posted control totals (tolerance 0.01 as in the earlier Populations gate). A deliberately broken fixture must fail.
2. **Reproduction control:** audit file plus the unchanged real-party rows reproduce the original Virginia transactions and control totals exactly.
3. **Balance control:** every generated journal balances.
4. **Added-rows-only control** (if any rows are added without replacing an original): filtering out generated rows leaves the originals unchanged.

## 4. What the generated population must supply

Design intent only; parameters are fitted to Virginia and are mode 1 content.

- **Stable taxpayers across years, with entry, exit and some re-entry**, so revenue instruments have a history and revenue scores are no longer all zero.
- **A mix of types**: for example withholding employers, estimated-tax filers, retail and wholesale sales-and-use remitters, seasonal or rental businesses, and deed or recording parties (institutional and one-off). The type list is a proposal for owner review.
- **Cadence by type and size** (for example biweekly, monthly, quarterly, seasonal), with heavy-tailed sizes.
- **Payroll**: stable employees with entry and exit.
- **Parameters** fitted to posted totals by agency, source and month. The totals stay the control.

Owner decision 2026-12-15: the taxpayer addition is enough for the Substrate gap. No further Substrate work is planned for this plan.

## 5. Views

- **View E** is implemented (`fc2eb3b`, `9fc1386`).
- **Event-record output** (`view_vendor_event_records.csv`, view contract §6.4): built and tested 2026-12-15 in `CKBViews` (uncommitted). It is a detailed view, so it keeps partitioned delivery.
- **Views F and G** (§6.2, §6.3): built and tested 2026-12-15 in `CKBViews` (uncommitted); owner approved 'where a spec exists'. They are reduced views. Their partitioned delivery (additive partials, prior-year and first-time columns computed at the reduction) and the expanded `ReportingPass` carrying of E, F, G and event records are **not built** and are part of work item 3.
- **§9 structural-loss additions:** declared, no approved spec, not built. New views are designed in mode 2 and implemented in mode 1, and the implementer builds the specification as written. Decide each before the run, because adding a view later reruns the pass.
- **Also to do:** grep `docs/` and `tracks/` for other declared views and list them.

## 6. Parallelism and critical path

AGENTS.md "Preserve Parallelism" and the Corpus Launch Gate apply.

- The 12-15 Virginia launch (`run_full_corpus.sh`, `views_pass`) runs one `5v` JVM for the cross-year views. It is a single-worker fan-in that nobody approved. **The fix is the first work item below.**
- Existing machinery, checked in code on 12-15: `scripts/run_reporting.sh --partitionPlan FILE --lanes N`, `ReportingPass` with `--ipidPartition`, `run_annual_from_partitions.sh`, `ReportingPartitionRecovery`, `run_pipeline.sh --monthlyJournalPartitions N`. These need expanded layout and opaque monthly prep.
- **Layout:** the corpus runs in the **expanded layout with opaque IDs and the identity map**, as the partitioned paths require. Virginia is no longer launched as `legacy` for this corpus. The identity map is `data/test_evidence/phase1_identity_upgrade_20261116/identity_map.csv`; owner to confirm.
- **Critical path (hypothesis):** per-year prep and posting, then per-IPID-partition extract, then one ordered reduce. Each partition's extract starts when its posting commits. The audit-file step is generation, before posting, and parallel by year and agency; its dependency is the original source files only.
- **Launch gate:** `run_full_corpus.sh` must refuse, or print a blocking line and exit, when any stage runs on one worker without a recorded owner approval. The receipt gets a "workers per stage" table.

## 7. Work order

| # | Work | Mode | Waits for | New physical pass |
|---|---|---|---|---|
| 1 | Review every commit 2026-12-02 to 2026-12-06 (55) against every script used for a full or exploration run: commit, intent, scripts that should carry it, scripts that do, scripts that do not. Start with `c41779d`, `0db7a8a`, `821d774`, `65922fb`, `345cae8`. | 1 | | No |
| 2 | Read the 12-06 audit section, `ipid-continuation/`, `retained-sequence-20261206/`, `run_annual_from_partitions.sh`, `ReportingPartitionRecovery.scala`. State which steps ran in parallel, how long each took and which needed a manual step. | 1 | | No |
| 3 | Make partitioned reporting the launch path in `run_full_corpus.sh`. Prove it on a bounded fixture with a must-fail case, controls unchanged against the single-JVM output on the same inputs, then comparable wall-clock. Any speed-up stays a hypothesis until timed. | 1 | 1, 2 | No (replaces the single `5v`) |
| 4 | Add the launch gate and the workers-per-stage receipt table. | 1 | 3 | No |
| 5 | Design the replacement audit file and generated-party population: Scala generator under the Populations gate, original row kept in the audit file, bounded fixture with positive and must-fail cases. | 1 | | No (pre-engine generation) |
| 6 | Decide event-record output, Views F and G, and list other declared views. Compile and test the uncommitted Scala only after the live Virginia run ends. | 1 (design in 2) | 3 | Event records: pass-plan entry required |
| 7 | Verify manifests: Virginia source (349 entries, one known gap: FY2009 PO file has no catalog entry), audit file, generated assignments. | 1 | 5 | No |
| 8 | Pass-plan comparison, launch receipt, then the full run through the partitioned path. | 1, owner approves | 3 to 7 | Compared with the pass plan first |

Items 3 and 5 do not wait for each other and can run in separate sessions.

## 7a. Decision 2026-12-15: rerun before encoding tests

The encoding tests need significant run time. The owner decided to redo the full corpus run first and run them on the new outputs. The finished 12-15 Virginia run (`9fc1386`, legacy layout, serial `5v`) is retained history. It is not the input to the encoding tests. Commit the built F, G and event-record code before the rerun so the run has a clean build identity.

## 8. Do not

- The 12-15 Virginia run has finished (`va_rc=0`); nothing is live. Check `ps` before compiling with `sbt` while any corpus run is active.
- Do not launch another corpus run on build `9fc1386`.
- Do not use any November figure for sizing or expectation.
- Do not reuse the 40,000-component synthetic run as the corpus. It is a rehearsal of the expanded layout.
- Do not add a physical pass without owner approval and a pass-plan entry.

## 9. Open items for the owner

1. Confirm the expanded layout with the identity map for Virginia in this corpus.
2. Confirm or edit the taxpayer type list in §4.
3. Confirm the no-party rule's scope: payroll, tax and deed revenue only, and that any other zero-instrument rows found in the data go to the owner before replacement.
4. Decide Views F and G, and whether the event-record output joins the partitioned path.
5. The disposition of the live Virginia run and the Dec 6 corrected flow as the template.
