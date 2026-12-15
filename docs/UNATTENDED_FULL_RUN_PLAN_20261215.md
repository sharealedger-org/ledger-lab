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
| 6 | `extract` | per IPID partition reporting extract (`run_reporting.sh --partitionPlan --lanes`), event records, partials for F and G | the partition's input years committed (**this is the barrier to resolve, see §6**) | partitions wide | `EXTRACT_COMPLETE` per partition |
| 7 | `reduce` | cross-partition reduction: reduced views A–D, F, G, E prior-year columns | all extracts | one ordered reduce (declared fan-in, owner approval) | `REDUCE_COMPLETE` |
| 8 | `controls` | financial checks against posted control totals and the audit file; View ties; row counts | reduce | one | all PASS |
| 9 | `evidence` | archive receipts, run summary, hash list of every output | controls | one | `RUN_COMPLETE` |

`RUN_COMPLETE` is written only when every stage's `COMPLETE` is present and no `FAILED` exists. A failed stage stops new work; running
steps finish (the existing stop rule in `run_full_corpus.sh`).

Parallelism check against the AGENTS.md rule (to be filled with measured numbers after the bounded fixture, §7): the only intended
single-worker stages are 0, 1, 7, 8 and 9. Stage 7 (the reduce) is the only one that needs an ordered fan-in, and AGENTS.md requires its
worker count and scope to be stated in the pass plan and approved. Stages 8 and 9 read bounded summaries.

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

1. **Barrier between posting and extract.** The partitioned extract reads IPID partitions of posted years. Can partition *p*'s extract
   start when every year's partition *p* has committed posting, instead of waiting for all years entirely? The 12-06 run's recovery used
   retained partitions for this. I have not yet read how `run_annual_from_partitions.sh` and the partition plan define "committed" per
   partition and year. Reading it is the first design task.
2. **Layout.** Expanded layout with opaque IDs and an identity map for Virginia too. `run_full_corpus.sh` currently requires a generated
   input receipt and `SOURCE_PAIR_CONTROL_READY` for expanded. Enrichment must produce both for Virginia-based inputs.
3. **Does one profile cover the 12-06 monthly shape and the Virginia scale?** The 12-06 rehearsal used 8 partitions and 4 lanes on a
   16 GB, 4-CPU host. The profile values for the full corpus are not settled and are not inferred from any earlier run's time.
4. **Disk.** The retained 12-06 rehearsal was 162 GB and the 12-15 Virginia output about 136 GB. A single clean run of the enriched
   corpus may be larger (up to about 30% more rows). The preflight needs a measured minimum, not a guess.
5. **Windows and CI.** The driver is Bash for macOS and Linux only, consistent with AGENTS.md.

## 7. Work order (extends enriched plan §7)

| # | Work | Needs |
|---|---|---|
| A | Read `run_annual_from_partitions.sh`, `run_reporting.sh`, `ReportingPartitionRecovery.scala` for the partition-commit contract; answer question 1 | none |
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
3. Decide whether the fixture used for E is the existing repo smoke fixture or a larger bounded Virginia slice (for example two fiscal
   years).
4. Say whether the audit framework (§5) is for this session or a later one.
