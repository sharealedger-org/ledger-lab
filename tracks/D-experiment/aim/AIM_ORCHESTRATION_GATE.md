# Architecture Gate Declaration: AIM orchestration (sequential, after the corpus run)

**Declared:** 2026-12-03 13:30 AZT (UTC−07:00), clock read 13:27:45. **Supersedes** the parallel-thread version of this
document, written earlier the same day (its header read 13:25 AZT; the clock reading nearest to it was 13:19:29).
**Author:** Bob (agent session). Status: **design only. No script, jar or schema changed.**
`scripts/` and `02-foundation/va_pipeline/target` stay frozen until `corpus_end` appears in
`corpus_wallclock_20261203_035700.csv` ([PHASE2_PLAN.md](../ccp/PHASE2_PLAN.md) step 0). At 13:27:45 the last stamp
was `views_start` 08:40:43. This extends [AIM_REPORTING_LANE_GATE.md](AIM_REPORTING_LANE_GATE.md).

**Timestamp correction.** Earlier entries in these two gate documents carry times of 12:50, 12:55, 13:05 and 13:35 AZT that I
entered without reading the clock. The 13:35 time was in the future when written. Clock readings I did take were 12:41:57,
13:10:50, 13:15:44, 13:17:54, 13:19:29, 13:26:51 and 13:27:45. Treat the unread times as approximate, and the order of the
entries as reliable.

Labels: **[owner]** decided by the owner; **[measured]** read from files or processes, limits stated;
**[proposed]** agent proposal, not accepted.

## 1. Direction (owner, 2026-12-03)

- **[owner]** AIM starts **after the corpus run has finished**. It is not a parallel thread, and it is out of the CCP runs.
- **[owner]** Steps 2 (`nle`) and 7 (crosswalk) are small enough that they need no parallelism.
- **[owner]** The corpus run may produce the AIM input files, including labels. This is the process of producing the reports AIM needs.
- **[owner]** Extract skew is to be fixed in the next run. (Revised 2026-12-03: the owner believes the fix is already in the code
  and is waiting on the rerun.)
- **[owner]** Chain AIM in: `run_aim.sh` runs automatically after the corpus run exits 0. Comparability for labels is not a
  concern, because no measured runs have been made yet. The script change waits for `corpus_end` (see §11).
- Earlier decisions that still stand: labels are written in extract; reference targets carry effective dates; vendor matching is
  aggressive with tier tags (lane gate §3.2); the crosswalk problem is worked now.

## 2. Two phases, one boundary

| Phase | Runs | Writes | Boundary |
|---|---|---|---|
| **Corpus run** (`run_full_corpus.sh`) | Posting, reporting sort, extract, reduce, combine | `FY*/`, `REPORT/`, including the AIM input files (`aim_*`, `relationships.csv`, label-decorated columns) | Ends at `corpus_end` |
| **AIM run** (new `scripts/run_aim.sh`) | Reference builds, verification, platform probe, MILM gates | `data/` reference files; `aim_runs/<stamp>/` | Starts after `corpus_end`. Reads only committed `REPORT/` |

The corpus run produces AIM's inputs, so AIM reads a finished report and never a partial one. **Rule:** the AIM run does not
write into engine output directories and does not feed the financial path.

## 3. What the sequential design removes

The parallel design had four hazards, from reading `with_job_slot.sh`, `run_full_corpus.sh` and `run_reporting.sh`. With AIM after
`corpus_end`:

| Earlier hazard | Now |
|---|---|
| H1: a failing AIM job writes `admission_$$.fail` into the corpus failure directory and cancels new corpus admissions | Gone. No corpus jobs are running. |
| H2: AIM competes for the shared admission slots | Gone. The AIM run can use the machine. |
| H3: a build could replace the jar the engine is running from | Narrower. Nothing is running, but a new build still replaces the jar the *next* corpus run uses. Record the git commit and jar hash in the AIM receipt, and do not rebuild between an AIM run and the corpus run it depends on. |
| H4: `REPORT.attempt/` is partial until the final rename | Gone. `corpus_end` follows the rename. A3 still checks `REPORT_COMPLETE`. |

No contention with the engine, so the earlier question of AIM overlap with extract and combine does not arise. No overlap stamps are needed.

## 4. Stages

```text
A0  trigger          corpus_end stamped, REPORT/REPORT_COMPLETE present
A1  reference build  nle, then crosswalk (sequential)                  steps 2 and 7
A2  verify           headers and row counts against baseline           read-only
A3  platform probe   rebuild aim_by_* from relationships.csv, compare  read-only; decides next run's outputs
A4  MILM gates       existing live specs, residual, scan               read-only
A5  receipt          AIM_RUN_COMPLETE + metrics                        never written on failure
```

A failure in any stage writes `AIM_RUN_FAILED` and stops the run. It does not touch the corpus run's markers.

### A0 Trigger
**[proposed]** `run_aim.sh` is started by the owner, or chained after `run_full_corpus.sh` exits 0. It refuses to start unless
`corpus_end` is in the corpus wall-clock CSV and `REPORT/REPORT_COMPLETE` reads `PASS`. The choice between manual and chained
is low-stakes and not decided.

### A1 Reference builds (steps 2 and 7)
Specified in [AIM_REPORTING_LANE_GATE.md](AIM_REPORTING_LANE_GATE.md) §3.1 and §3.2. Both are read-only on source, bounded
memory, one core each, and run one after the other. The one-core read time is an estimate: `nle` about 7 minutes from a 40 s
`awk` measurement of one 550 MB file, and the crosswalk not measured (11 GB). Both are corrected from the broken versions
(findings F1–F6) before they run.

### A2 Verify
Read the committed `REPORT/` and check:
- `REPORT_COMPLETE` is `PASS` and `reconciliation_failures` in `extract_metrics.csv` is 0.
- The five `aim_*` files and `relationships.csv` exist, with expected headers.
- Row counts against the last committed run (`REPORT_20261202_082648`): `relationships.csv` was 3,872,842 rows [measured]. A
  difference is reported, not failed, because the input corpus may differ.
- `extract_metrics.csv` carries `aim_summary_rows`, `aim_by_agency_rows`, `aim_by_vendor_rows`, `aim_tuples_rows` and
  `aim_residuals_rows` (`ReportingPass.scala:451–453`), each equal to its file's line count less the header.
- Once the label lookup exists: `labels_missing` is absent or false, and the share of `commodity_description` values that are
  blank is reported.

### A3 Platform probe (new Scala, not yet written)
**Claim to falsify:** a Scala session can compute `aim_by_agency`, `aim_by_vendor`, `aim_summary` and `aim_tuples` from
`relationships.csv` on demand, matching the engine-written files, at an acceptable elapsed time and memory.

| Item | Declaration |
|---|---|
| Process | One bounded Scala process; streams `relationships.csv` (609 MB in the last run) once; no whole-file collection. |
| Comparison | Row-for-row equality with each engine-written file. `aim_summary.vendor_count` is a distinct count and the column to watch: it cannot be rebuilt from `aim_by_agency`, but it can from the base. |
| Reported | Elapsed seconds, peak memory, rows per file, equal or not. Elapsed time is session cost, kept apart from the engine's cost-curve measurements. |
| Decision it makes | If the platform reproduces the views in acceptable time, a later engine run can drop them. If not, an indexed base is the next build (PHASE2_PLAN principle 14). **No such decision is made here.** |
| Python | Not used. |

A3 needs a new Scala entry point and its own architecture-gate declaration before code is written.

### A4 MILM gates
Run with `MilmSession.loadFromReport` on the committed `REPORT/`: the existing live gates; the Kaveh Ofogh (`809173805`) FY2014
residual (MILM_DESIGN open item 7); the corpus-wide scan using the tuple index and the residual together. Item 8 (NIGP 94874)
needs labels, which the next corpus run's extract can supply (§5).

## 5. Labels: the earlier gap closes

The earlier gate said labels would first appear one run late, because the lane started mid-run and could not feed the same run's
extract. With AIM after `corpus_end` that no longer holds:

1. This run ends. `nle` runs as AIM step A1 and writes `data/aRefNigpCSV.txt`.
2. The next corpus run's extract reads that file and writes `commodity_description`.

`nle` depends only on raw PO files, not on this run's output, so it can run any time before the next launch. **The next run
therefore carries labels**, provided `nle` has run first and the extract-side lookup has been added. If the file is absent,
extract writes an empty description and sets `labels_missing=true` in `extract_metrics.csv`, and the run is not failed.
**[proposed]**

## 6. What the corpus run now carries, and its cost

**[owner]** The corpus run produces the AIM input files. That includes the five `aim_*` views, which `ReportingPass` writes in
extract unconditionally (I found no parameter that turns them off, though I searched only a few names), and the planned
`commodity_description` column. The earlier open question, whether CCP runs should skip them, is therefore answered: they stay.

Consequences, stated so they are not lost:
- Extract bytes and time include AIM output. The label column adds about 115 MB to `relationships.csv` (+19% of 609 MB), taken from the
  header comment's 30 B per row, **unmeasured**.
- **[owner, 2026-12-03]** Label comparability is not a concern: no measured runs exist yet. This replaces my earlier proposal that
  the run's recorded options name the view set and label presence.
- If A3 shows the platform can derive the `aim_*` views, the view set changes again.

## 7. Elapsed time

- **Critical path.** The corpus run's path is unchanged. After `corpus_end`, the AIM run's path is A1, A2, A3, A4. A1 has no dependency on the report, so
  it can run before the corpus run ends. The owner chose after, so it is not on any critical path. It runs while nothing else is waiting on it.
- **Barrier.** A2–A4 need the committed `REPORT/`. There is no partial result worth reading.
- **Extract skew.** **[owner]** To be fixed in the next run. **[measured]** Spill counts of 1, 0 and 366,947 across workers 0, 1 and 3 in the live
  run, and a 5 s `extract_0` in the prior run. I have not found the cause. Re-read the counts on the next run to confirm the fix.
  The skew no longer affects any AIM trigger, because the trigger is `corpus_end`.

## 8. Gate checklist (AGENTIC_ARCHITECTURE_GATES §1)

| Gate item | This design |
|---|---|
| Research question | Can AIM analysis run on a platform derived from committed engine output, without adding to the financial path? |
| Logical owner | 05 perspectives / AIM, with reference builders as inputs to the next extract |
| Process and pass boundary | New bounded processes after `corpus_end`. No new sort. No pass added to the engine |
| Schemas | `relationships.csv` and `aim_*` as written today; reference-file schemas in the lane gate §3 |
| Canonical versus analytical | All AIM outputs are analytical or reference. No SJE read or written |
| Controls | A2 equality checks. A3 row-for-row comparison |
| Lineage and effective dates | Reference files carry effective dates (owner). Receipt records engine run stamp, jar hash and git commit |
| Metrics | Per-stage elapsed and peak memory (`/usr/bin/time -l`, as in `run_reporting.sh`), in AIM-owned files |

## 9. Not established

- No measurement of any AIM step's cost. The `nle` estimate rests on one `awk` timing at load 6.
- No proof that the platform can replace the `aim_*` views. That is A3's claim.
- The corrected `nle`, the crosswalk and the A3 probe do not exist yet.
- No claim the live run will pass A2. It has not reached `REPORT/`.

## 10. Work order

1. After `corpus_end`: read-only checks from the lane gate §4, falsifiers 1–3.
2. Fix `nle`; rewrite the crosswalk; run both (A1). `nle` must finish before the next corpus launch.
3. Add the extract-side label lookup and the extract skew fix to the engine, with the unchanged baseline fixture compared first.
4. Write the A3 probe gate and entry point.
5. Write `scripts/run_aim.sh`: Bash only, calls compiled Scala entry points, own markers and stamps.
6. Run the AIM run against `REPORT_20261202_082648` as a bounded dry run, then against the new `REPORT/`.

## 11. Finding: the `aim_*` views are not in the combine list (read 2026-12-03 14:03 AZT)

**[measured, from source and the running jar's constants]** Combine copies per-vendor views by a fixed name list
(`ReportingPartitionCombine.vendorNames`, line 11). That list holds `aim_movements`, `aim_balances` and `aim_combined`. It does **not**
hold `aim_summary`, `aim_by_agency`, `aim_by_vendor`, `aim_tuples` or `aim_residuals`. I searched the sources and scripts for any other
path that moves those five files out of `workers/` and found none. `run_reporting.sh` then moves `combined/*` up and runs
`rm -rf "$attempt/workers"` (lines 247–251).

**What follows, if nothing else copies them.** The live run `20261203_035700` writes the five files in each worker's extract, then loses
them when `workers/` is deleted. The finished `REPORT/` would have `relationships.csv` but no `aim_tuples.csv` and so on. The last
committed report `REPORT_20261202_082648` predates those writers and also lacks them (it has only the three older `aim_*` files).
I have not seen the live run's final `REPORT/`, so this is a prediction from code, not an observation.

**Per-vendor versus global.** `aim_by_vendor`, `aim_tuples` and `aim_residuals` are vendor-keyed (first column `vendor_id`), so combine
could copy them the same way as `aim_movements`. `aim_summary` and `aim_by_agency` are cross-vendor sums keyed by year, event,
class and agency. Each worker writes only its own vendor range's totals, so a correct report needs a **sum across workers** (the
`globals` path, as for `cross_vendor_totals`), not a copy. Copying `aim_summary` per worker would give four partial tables.
`vendor_count` in particular cannot be summed across workers unless vendor ranges are disjoint, which they are by construction, so
a sum is valid there. I have not tested this.

**Why this does not block the owner's plan.** Per the owner, `scripts/` and the jar are not to change until the run ends. This finding
does not change what the live run writes. It changes what is recoverable:

1. Before `workers/` is deleted, the five per-worker files exist on disk now (worker 3 held 429,284 `aim_tuples` rows when I checked).
   They could be copied out by hand, outside the run, if the owner wants them. This copies run output and does not touch the jar or scripts, but
   it must happen **before** the run reaches the `rm -rf`. I have not done it. It needs the owner's decision, and the run is still at
   `views_start`, so there is time.
2. Otherwise the fix is a combine change (`vendorNames` plus a global sum for `aim_summary` and `aim_by_agency`) and a rerun.

**Decision for the owner:** copy the per-worker `aim_*` files out of the live run's `workers/` before it deletes them, or accept
that this run's report will lack them and fix combine for the next run.

### 11.1 Salvage of the per-worker `aim_*` files (2026-12-03 14:35 AZT, clock read 14:33)

**[owner]** Space and performance are not a concern, so the per-worker files are copied out of `REPORT.attempt/workers/`
before `run_reporting.sh` deletes it (line 251). No script, jar or run output was modified.

- **Destination:** `$HOME/workspace/va_fresh_logs/aim_salvage_20261203_035700/w<n>/`. Nothing in `run_full_corpus.sh`,
  `run_reporting.sh`, `job_admission.sh` or `with_job_slot.sh` removes that directory (the only `rm -rf` is `run_reporting.sh:251`).
- **Workers 0, 1 and 3** were copied after their `EXTRACT_COMPLETE` appeared, which `ReportingPass` writes after `writers.foreach(_.flush())`
  and the writer-error check (line 466 then 473). SHA-256 of every copy matches its source. Copied: the five `aim_*` files,
  `extract_metrics.csv` and `EXTRACT_COMPLETE`. Total about 57 MB; worker 3 holds nearly all of it.
- **Worker 2** was still extracting at copy time. A background watcher (`salvage_w2.log` in the same directory) copies it after
  its `EXTRACT_COMPLETE` appears, verifies checksums, and writes `W2_DONE`. If `workers/` is deleted first, it logs that and stops.
  Until `W2_DONE` exists, the salvage is **incomplete** and worker 2's share is missing.
- **Caveats.** These are per-worker partials, not the final views. `aim_by_vendor`, `aim_tuples` and `aim_residuals` are
  vendor-keyed and can be concatenated in worker order. `aim_summary` and `aim_by_agency` are partial cross-vendor sums and
  still need combining: `row_count` and `total_amount` add across workers. `vendor_count` adds only because vendor ranges are
  disjoint. **`agency_count` very likely does not add**, since one agency appears under vendors in several workers. I have not read the flush code to
  confirm this, so treat `agency_count` from a naive sum as untrusted.
- **Not verified:** that the salvaged files are complete for the whole run. Worker 0 and 1 hold three rows between them, which is
  consistent with the earlier extract-skew observation, not a sign of a fault.
