# Unattended full run: plan and dashboard framework

**Written:** 2026-12-15 10:19:35 AZT (UTC−07:00), clock read before writing. **Author:** Bob (agent session), mode 1 (Build).
**Status:** plan for owner review. Nothing here is built, launched or authorized. It extends
[`ENRICHED_CORPUS_PLAN_20261215.md`](ENRICHED_CORPUS_PLAN_20261215.md) (what to build) with the run shape and the dashboard contract.
The download is **not** part of this run. It stays its own script, `scripts/download_corpus_zenodo.sh`, because of its time.

## 1. Goal

A new user with a clean checkout and an already-downloaded Virginia data root runs one command and, with no intervention, gets from the
downloaded files to the reporting outputs. The run includes enrichment (audit file and generated rows), the financial run, the views and
the reporting. The dashboard follows every stage. The same receipts are the framework for the repository audit, which may be a later
session.

```bash
bash scripts/run_unattended.sh --dataRoot /path/to/downloaded/root --workRoot /path/to/new/empty/dir
```

Everything not named on that line comes from a committed run profile (`profiles/enriched_full.conf`, a list of years, lanes, partition
count, thresholds, input manifests). The profile is copied into `workRoot` at launch.

## 2. What exists and what is missing (read from the scripts on 2026-12-15)

| Piece | State |
|---|---|
| Download | `scripts/download_corpus_zenodo.sh` exists (385 files, SHA-256 against `data/corpus_profile/source_catalog.csv`). Out of scope here. |
| Generation | `scripts/run_phase2_corpus.sh --generate-only` runs Scala `PhaseTwoCorpus`, inspections, `CorpusSourceAssessment`, writes `STATUS`, `GENERATION_COMPLETE` and `generated_input_sha256.txt`. It generates a fictional corpus from a config, not an enrichment of Virginia. The enrichment generator and audit file do not exist yet (enriched plan §3, §7 item 5). |
| Corpus run | `scripts/run_full_corpus.sh`: prep lanes, chain pool, one serial cross-year `5v`, IL controls, synthetic financial checks, evidence archive. Takes its input root, identity map and receipt as arguments. |
| Partitioned reporting | `scripts/run_reporting.sh --partitionPlan FILE --lanes N`, `ReportingPass --ipidPartition`, recovery by `ReportingPartitionRecovery`, `run_annual_from_partitions.sh`. Not called by `run_full_corpus.sh`. |
| End-to-end driver | **None.** No committed script runs generation, corpus and reporting in sequence. The 12-06 run's `RUN_STATUS` file is read by the dashboard (`dashboard_full_corpus.sh` lines 22, 99, 307) but **no committed script writes it**. The driver that launched the 12-06 run is not in `scripts/` under a name I found. |
| Dashboard | Two permanent scripts (HTML and terminal) that share one status reader. They read `VA_SYNTHETIC_RUN`, `VA_LOGS`, `VA_OUT`, `VA_REPORT_RUN`, `VA_AIM_RUN`, `VA_CLEANUP_RUN`, `VA_CCP_RUN` from the environment, and `STATUS`, receipt files, `corpus_wallclock_*.csv`, `markers_*`. |

Consequence: the unattended driver is new Bash orchestration, and the dashboard needs one convention (§4) so it can follow it without
its own list of environment variables.

## 3. Stages, receipts and parallelism

One driver, `scripts/run_unattended.sh` (Bash only: ordered job control, exit codes, marker files, calls to compiled Scala and to the
existing scripts; no financial logic). Each stage writes `STARTED`, `COMPLETE` or `FAILED` under `workRoot/stages/<id>/`, with a
timestamp, the exit code and the log path.

| # | Stage id | What runs | Starts when | Parallel shape | Gate before the next stage |
|---|---|---|---|---|---|
| 0 | `preflight` | Free disk against the profile minimum, JDK and sbt versions, `git` clean and commit recorded, `dataRoot` manifest check against the catalog (hash-checked, no download) | launch | one | all pass, else stop with a named reason |
| 1 | `compile` | `sbt compile` once, classpath exported (`VA_PIPELINE_CLASSPATH`) so later steps do not boot sbt per job | preflight | one | classpath file present |
| 2 | `enrich_generate` | Scala generator: audit file, generated parties and rows, identity map, generation hash receipt. Per year and agency partitions | compile | lanes wide, by year | generation receipt, sum control (enriched plan §3) |
| 3 | `enrich_verify` | Scala checks: replacements sum to originals, reproduction control, balance, a must-fail fixture | each year's generation commits | by year | all controls PASS |
| 4 | `prep` | per year `ttl,2p,2m` | each year's `enrich_verify` | lanes wide | `prep_<yy>.ok` |
| 5 | `post` | per year posting (`chain`), IL controls | each year's `prep` | chain width = lanes | `chain_<yy>.ok` |
| 6 | `extract` | per IPID partition reporting extract (`run_reporting.sh --partitionPlan --lanes`). Each extract commits its detailed view files and the partial results for reduced views | the partition's input years committed (**barrier to resolve, §6 question 1**) | **parallel**, partitions wide | `EXTRACT_COMPLETE` per partition |
| 7a | `deliver_detailed` | Views whose key is inside the IPID (B, E, event records): no reduce, no sort. The set of partition files **is** the output; publish a manifest in range order | all extracts | no work beyond the manifest | manifest hash |
| 7b | `deliver_sorted` | A detailed view that needs one globally ordered file but no reduction: the partition files are streamed into a sort that writes one output. **None identified yet** | all extracts | one sort per such view | `SORT_COMPLETE` |
| 7c | `reduce` | Reduced views that cut across IPID (A, C, D, F, G): the sort consumes every partition's partials together, orders by the reduction key, streams into the reducer. F and G prior-year and first-time columns are computed here | all extracts | **serial per view unless the reduction key can be split into independent ranges** (§3a) | `REDUCE_COMPLETE` per view |
| 8 | `controls` | financial checks against posted control totals and the audit file; View ties; row counts | 7a to 7c | one | all PASS |
| 9 | `evidence` | archive receipts, run summary, hash list of every output | controls | one | `RUN_COMPLETE` |

`RUN_COMPLETE` is written only when every stage's `COMPLETE` is present and no `FAILED` exists. A failed stage stops new work; running
steps finish (the existing stop rule in `run_full_corpus.sh`).

### 3a. Delivery rule for views across IPID partitions (owner, 2026-12-15; matches `CKB_LAYER_EXECUTION_MODEL.md`, Views Across IPID Partitions)

1. **Needs a reduce:** the reduce phase reads every partition's partial output into the sort, then the reducer.
2. **No reduce, but needs a sort:** the set of partition files is run into a sort that writes one output.
3. **Neither:** the set of IPID-partitioned files composes the output.

Applied to the current views (my reading of the keys in `CKBViews.scala`; not yet checked against `ReportingPass` or run):

| View | Key | Class | Stage |
|---|---|---|---|
| B survival, E vendor-year events, event records | vendor (inside the IPID) | 3, composed | 7a |
| A monthly order volume | period, class, agency | 1, reduce | 7c |
| C agency-year commodity mix | agency, year, class | 1, reduce | 7c |
| D agency-year payment totals | agency, year, fund, object | 1, reduce | 7c |
| F agency-year events | agency, year | 1, reduce | 7c |
| G agency-class-year mix | agency, class, year | 1, reduce | 7c |
| class 2 (sort only) | | none identified | 7b |

Which stages are not parallel (widths are proposals; no run has measured them):

| Stage | Parallel? | Dependency or constraint that would justify serial |
|---|---|---|
| 0 preflight | no | host checks; seconds |
| 1 compile | no | one build, classpath shared by every later job |
| 2 enrich_generate | yes, by year and agency | none; reads original source files only |
| 3 enrich_verify | yes, by year | each year's generation commit |
| 4 prep | yes, lanes wide | per year |
| 5 post | yes, by year (and by IPID partition within a year, as `run_annual_from_partitions.sh` does) | per year or partition |
| 6 extract | yes, by IPID partition | the barrier in §6 question 1 |
| 7a deliver_detailed | trivial | manifest only |
| 7b deliver_sorted | one sort per view | the single ordered output the consumer needs |
| **7c reduce** | **no by default** | a reduce reads all partitions of its view. It can run **per view in parallel** (A, C, D, F, G are independent), and **per key range** where the reduction key allows (for example agency ranges for F and G). Each needs a stated worker count and your approval if it collapses |
| 8 controls | no | bounded summaries |
| 9 evidence | no | hash list over committed outputs |

So the stages that are not parallel as I would first build them are 0, 1, 7b, 7c (per view, until split by key range), 8 and 9. Of these only 7c is a material fan-in, and it is where AGENTS.md requires the worker count and scope in the pass plan before launch.

### 3b. Two smoke tests

1. **Existing** `scripts/run_repo_fixture_smoke_test.sh`: one year, one partition. It proves the path and the controls. It cannot show concurrency.
2. **New parallelism smoke test** (proposed): a bounded multi-year fixture that runs the unattended driver end to end with at least three fiscal years and at least four IPID partitions, and a lane count of at least two. It asserts, from the stage receipts, not from timing claims:
   - at least two prep jobs, two posting jobs and two extracts overlap in time (start and end stamps in the stage receipts);
   - the partition files compose the same B, E and event-record content as a single-JVM run on the same inputs, and the reduced views (A, C, D, F, G) equal the single-JVM output;
   - the F and G prior-year and first-time columns match the single-JVM output across year boundaries;
   - a **must-fail case**: remove one committed partition and require the driver to stop, write `FAILED` and never write `RUN_COMPLETE`;
   - the per-stage workers table is present in the evidence bundle.
   It takes minutes, not hours because the fixture is small (unmeasured; the duration is a hypothesis until timed).
   **Fixture source (Bob's choice, owner had no preference):** the Scala generator (`PhaseTwoCorpus`) with a small committed
   configuration, for example a few hundred components over four fiscal years, in the expanded layout with its identity map and
   generation receipt. Reasons: the generator already produces what the expanded driver path requires (identity map, hash receipt, vendor
   master, dimensions), the output is known in size, and a Virginia slice would need the enrichment stage that is not built yet. When
   stages 2 and 3 exist, add a second configuration that runs the enrichment on a three-year Virginia slice. The component count and
   year list are set when the fixture is built, then recorded in the profile.

## 4. Dashboard contract

Principle: the dashboard only reads. The driver and its stages write receipts; the dashboard shows them. To follow a whole run it needs
**one** path, not seven environment variables.

- The driver writes `workRoot/RUN_STATUS` (one line: the current stage and state, or `complete`, or `failed <stage> rc=N`) and exports
  `VA_RUN_ROOT=workRoot`. This also gives `RUN_STATUS` a writer; at present it has none in the repository.
- `dashboard_*` functions look for `VA_RUN_ROOT` first and derive `VA_SYNTHETIC_RUN`, `VA_LOGS`, `VA_OUT`, `VA_REPORT_RUN` from fixed
  subpaths. The existing variables still override, so current uses keep working.
- Stage table, one row per stage id above: state (Queued, Running, Done, Failed), start, end, elapsed, workers in use and the
  constraint for a serial stage. Elapsed is wall-clock. Add a **workers per stage** column and **stage overlap** (which stages ran at
  the same time), which the AGENTS.md elapsed-time rule asks the launch receipt to carry.
- Show the commit, profile name, input manifest hash and the enrichment receipt hash at the top, so a screenshot identifies the run.
- Keep the fiscal-year grid and the per-partition extract rows already described in `docs/CORPUS_DASHBOARD.md`.
- Update `docs/CORPUS_DASHBOARD.md` for the new variable and the stage table. The AGENTS.md rule stands: improve the two permanent
  files; do not write a new dashboard script.

## 5. Receipts that become the audit framework

Every stage's `COMPLETE` file records: stage id, commit, profile hash, input receipt hashes, output hash list, row counts and the
controls it ran with result. The run's evidence bundle is the union. A later audit session reads receipts, not logs: for each AGENTS.md
rule, which receipt shows it (for example: parallel stage widths → stage table; Scala-only financial path → process receipts;
enrichment reproduction control → stage 3; physical pass accounting → the pass plan against the stage 6 and 7 receipts). Whether that
audit is run in this session or another depends on context.

## 6. Open questions before building

1. **Extract start (resolved by owner, 2026-12-15).** Extracts start in parallel, one per IPID partition. Reason (GenevaERS history, owner): GenevaERS once wrote every thread's output to one consolidated set of extract files, and the waiting on those parallel writes consumed much CPU. It has moved toward managing the files (each thread commits its own, the set is the output) over consolidated writes. This is the same principle as §3a. Remaining detail, my reading and not yet checked in the code: partition *p*'s extract starts when partition *p* of every year it reads has committed posting, not when all partitions of all years have. Work item A checks how `run_annual_from_partitions.sh` and `ReportingPartitionRecovery.scala` record that commit.
2. **Layout.** Expanded layout with opaque IDs and an identity map for Virginia too. `run_full_corpus.sh` currently requires a generated
   input receipt and `SOURCE_PAIR_CONTROL_READY` for expanded. Enrichment must produce both for Virginia-based inputs.
3. **Does one profile cover the 12-06 monthly shape and the Virginia scale?** The 12-06 rehearsal used 8 partitions and 4 lanes on a
   16 GB, 4-CPU host. The profile values for the full corpus are not settled and are not inferred from any earlier run's time.
4. **Disk.** The retained 12-06 rehearsal was 162 GB and the 12-15 Virginia output about 136 GB. A single clean run of the enriched
   corpus may be larger (up to about 30% more rows). The preflight needs a measured minimum, not a guess.
5. **Windows and CI.** The driver is Bash for macOS and Linux only, consistent with AGENTS.md.

## 6a. Work item A result: the partition-commit contract (read 2026-12-15 10:44 AZT, Bob)

Read: `run_annual_from_partitions.sh`, `run_reporting.sh`, `run_monthly_segment_posting.sh`, `run_monthly_cutoff_reporting.sh`,
`run_ccp_pilot.sh` (lines 1 to 150), `ReportingPartitionRecovery.scala`, `MonthlyJournalSegments.scala`, `MonthlySegmentPosting.scala`,
`ExpandedJournalPartitions.scala`, `ReportingPass.scala` (head), `ReportingSupport.scala` (`ReportingReduce`), `LedgerApp.scala` (dispatch).
Not run. These are findings from the code.

**1. A per-partition commit exists and is written at three places.**
- *Journal segments, at prep (step `2m`):* `run_pipeline.sh --monthlyJournalPartitions N` makes `2m` write
  `<range>/<month>/FY<yy>/SortedJEFY<yy>merged.csv` with a SHA-256 sidecar, then publishes `monthly_journal/partitions.csv` by atomic move
  (`MonthlyJournalSegments`). Requires opaque identity, expanded layout and monthly granularity, steps exactly `ttl,2p,2m`.
- *Posting, per range:* `run_monthly_segment_posting.sh OUT CATALOGS FROM UNTIL RANGES LANES` runs one `MonthlySegmentPosting` JVM per IPID range
  through `xargs -P lanes`. Each range validates its journal receipts, posts month by month and writes `<range>/<month>/metrics/run_manifest.csv`
  (`status complete`) plus `posted_months.csv`, then atomically moves its directory. **Posting is parallel across ranges.** A batch's `STATUS`
  file reads `complete` only after every range finishes.
- *Extract, per range:* `run_reporting.sh --partitionPlan FILE --lanes N` runs one `5v` extract per plan line (`--ipidPartition id --ipidPartitionCount N`),
  at most `lanes` at a time, each writing `EXTRACT_COMPLETE` under `partitions/<id>/` (`ReportingPass.scala:593`).

**2. What an extract needs to start.** `run_reporting.sh` checks that every input directory has `metrics/run_manifest.csv` with status
`complete` (lines 85 to 93). `run_monthly_cutoff_reporting.sh` builds the plan from each range's `posted_months.csv` and each month's `run_manifest.csv`.
So the commit that matters is per range and per month: range *p* can be extracted when range *p*'s months are committed. Nothing in the extract
needs range *q*.

**3. What is not per partition today (the barriers):**
- `run_monthly_cutoff_reporting.sh` requires each batch's `STATUS == complete` (line 24), which is the whole batch, all ranges.
- `run_reporting.sh` takes the plan whole: it starts partition 0 up to *lanes* at a time, and it does so only after the plan file exists.
  It does not wait for or poll anything. The plan is complete when it starts.
- `ReportingReduce` (`--step 5r`) requires every `EXTRACT_COMPLETE` before it begins and writes `PARTITION_SORTS_READY` and per-partition
  `sort-<i>.started/.complete` markers. Its sort phase already runs the per-partition sorts on up to `--sortLanes` threads, then one merge.

**So the owner's decision (extract per IPID partition in parallel) is already how `run_reporting.sh` works, and the contract it needs
(per range and per month `run_manifest.csv`) already exists. The one global barrier before extract is the batch-level `STATUS`, plus
`run_reporting.sh` waiting for its whole plan.** Starting a range's extract as soon as that range's posting commits would mean replacing the
batch check by a per-range check. That is orchestration only; I have not designed it or tested it.

**4. Finding that changes the plan: the partitioned path does not write the vendor views.**
`CKBViews.apply` sends `reportProfile=expanded` to `ReportingPass` (line 317), and `ReportingPass` writes AIM feature files
(`movement_history.csv`, `balance_history.csv`, `aim_*.csv`, `relationships.csv`, ...) and the spill that `ReportingReduce` turns into
`cross_vendor_totals.csv`. A search of the Scala sources shows `view_*.csv` names only in `CKBViews` itself, and in no other file.
So Views A to G and the event records are written only by the legacy single-pass `5v`, not by the partitioned extract.

Consequence for stages 6 and 7: the delivery classes in §3a are the right target, but **today there is nothing in the partitioned path to
deliver for Views A to G**. To get them partition-parallel the extract (`ReportingPass --ipidPartition`) must write them. I have not read all of
`ReportingPass` and did not check whether it computes any view equivalent.

**5. What the findings imply for the build order:**
1. Views B and E and the event records are keyed by vendor, so each partition's extract can write its own file and no reduce is needed (class 3).
   That needs `CKBViews` logic added to the partitioned extract, or a call into it per partition.
2. Views A, C, D, F and G cross vendors. Each extract writes partials to a spill and `ReportingReduce` sorts and combines them, as it does today for
   `cross_vendor_totals.csv`. `ReportingReduce` is single-purpose (one totals file); it would need to accept the view partials. The F and G
   prior-year and first-time columns are computed in that reduce.
3. This is new Scala in the engine path and **counts as a physical-pass accounting item under the AGENTS.md Corpus Launch Gate**: no new pass is
   created if the views are computed during the extract's existing read, but that must be shown in the pass plan before launch.

## 7. Work order (extends enriched plan §7)

| # | Work | Needs |
|---|---|---|
| A | **Done 2026-12-15 (§6a).** Partition-commit contract read; question 1 answered. | none |
| A2 | **New (from §6a finding 4).** Carry Views A to G and the event records in the partitioned path: per-partition extract writes B, E and event records; partials for A, C, D, F, G feed a reduce that computes F/G prior-year and first-time columns. Needs a read of all of `ReportingPass` first, then a design reviewed with the pass plan | A |
| A3 | Replace the batch-level `STATUS == complete` check in `run_monthly_cutoff_reporting.sh` with a per-range check, so a range's extract starts when that range's months commit. Orchestration only | A |
| B | Write the stage and receipt contract (`docs/` page) and the profile file format | A |
| C | Build `scripts/run_unattended.sh` for stages 0, 1, 4, 5, 6, 7 on the existing machinery, with the dashboard `VA_RUN_ROOT` support; test on `run_repo_fixture_smoke_test.sh`-sized data with a must-fail case | B |
| D | Build the enrichment stages 2 and 3 (enriched plan §7 item 5) and plug them in | C |
| E | Bounded-fixture run through the whole driver; compare observed reads, spills and receipts with the pass plan; record workers per stage | D |
| F | Full launch, owner approval | E |

Items A to C do not touch the engine's financial logic and do not need the owner's pass-plan approval beyond what is written above.
Stage 7's worker count and the enrichment's new generation pass need that approval before F.

## 8. What I need from the owner

1. Approve this shape (one driver, stage receipts, `VA_RUN_ROOT` for the dashboard), or change it.
2. Confirm `dataRoot` means the layout the downloader already produces (`VARawFiles`, `VAPOData`, `aRef*` tables).
3. Settled (owner, 2026-12-15): keep the existing smoke test, add the multi-year parallelism test in §3b. The fixture source is Bob's choice, recorded in §3b.
4. Audit framework (§5): next session (owner, 2026-12-15).
