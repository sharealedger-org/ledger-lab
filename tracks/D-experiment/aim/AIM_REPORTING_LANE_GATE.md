# Architecture Gate Declaration: AIM Reporting Lane (labels, dated reference targets, crosswalk)

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

**Declared:** 2026-12-03 12:50 AZT (UTC−07:00)
**Author:** Bob (agent session). Status: **design only. No code, script or schema changed.**
Live run `20261203_035700` is in the extract stage (`views_start` 08:40:43; no `corpus_end`), so `scripts/`
and `02-foundation/va_pipeline/target` stay frozen. This document is allowed under
[PHASE2_PLAN.md](../ccp/PHASE2_PLAN.md) step 0.

Each statement is marked **[owner]** (decided by the owner, 2026-12-03), **[measured]** (read from
retained data, limits stated) or **[proposed]** (agent proposal, not accepted).

## 1. Direction

- **[owner, final]** AIM starts **after the corpus run finishes**, and it is out of CCP runs. Steps 2 (`nle`) and 7
  (crosswalk) are small enough that no parallelism is needed. The corpus run produces the AIM input files, with labels. See
  [AIM_ORCHESTRATION_GATE.md](AIM_ORCHESTRATION_GATE.md). This **supersedes** two earlier owner statements, kept here as history:
  "start with reduce", and "start at the end of the first extract". The mid-run trigger, the first-extract skew analysis and the
  parallel-lane resource estimates in §5 below no longer apply.
- **[owner]** NIGP labels are looked up in extract and written into the final report outputs.
- **[owner]** Vendor matching is aggressive, not conservative, because the data is synthetic (§3.2).
- **[owner]** Reference-lookup targets carry effective dates, even though the views do not carry
  effectiveness into the join today.
- **[owner]** The eVA→VA crosswalk problem is worked now.

## 2. Findings from reading the code and data (all [measured], with limits)

| # | Finding | Evidence | Limit |
|---|---|---|---|
| F1 | `NigpLabelExtract` is mis-specified for the raw PO files. Its comment says "< 1 second"; the input is 6.0 GB (`VA_opendata_FY*.txt`). One 550 MB file took 40 s under `awk` at load 6. | `ls`, `awk` timing | `awk`, not the Scala step; one file |
| F2 | The raw PO files start with a blank line, then a quoted header. `NigpLabelExtract` reads line 1 as the header, so the real header row is read as data and could enter the labels as code `NIGPCODE`. | `od -c` of `VA_opendata_FY2012.txt` | Inferred from reading the code; the step has not been run on these files |
| F3 | `NigpLabelExtract` splits each physical line on tab. The PO files hold records with embedded line breaks, so columns shift for those records. [`PORecordReader`](../../../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/PORecordReader.scala) already finds record boundaries by structure and returns fields unquoted. | `PORecordReader` header comment | Not measured how many records shift |
| F4 | Distinct NIGP codes in FY2012: 5,458 (first-seen description kept). A label table is small. | `awk` over one file | One year; a code seen in other years with another description is not counted |
| F5 | **`EvaCrosswalk` parses the eVA CSV with `line.split(",")`.** eVA fields contain quoted commas. In the first 200 KB of `eva_procurement_2016.csv`, 335 of 470 rows had a different width from the 44-column header. | `python3` width count on one sample | One file head; Python used only for this read-only check |
| F6 | Crosswalk v1 matched 1,462 of 128,170 eVA IDs. 119,818 of those "IDs" do not look like IDs (`#`, `#1287`, `LINE ITEM#4`). The eVA ID column was read from shifted fields. The 1.1% match rate is therefore mostly a parse failure, and name matching is not yet tested. | `eva_crosswalk.csv` | ID pattern is a heuristic |
| F7 | `EvaSourcePrep` uses the same `split(",")` (line 188). `eva_source_truth.csv` has 28,746 rows; 28,726 look like codes and 20 do not (`2-Mandatory Statewide Contract`, `LINE ITEM#4`). Whether any archetype statistic was computed from a shifted column is unknown. | `eva_source_truth.csv`, `EvaSourcePrep.scala:188` | Not tested. Reported as a risk to the AIM-v1 admission evidence, not a finding of error |
| F8 | The eVA files cover 2016–2027; the Virginia corpus covers FY2003–FY2016. The overlap is at most one year. | file names | The VA PO directory also holds FY2017 and FY2018 files, outside the corpus |
| F9 | The VA PO file carries `PONUMBER`, `VENDORID` (9-digit), `VENDORNAME`, address, city, postal code and NIGP code. eVA carries `Order #` (for example `A199_A160000396-V4`), `eVA ID`, `Vendor Name`, address, postal code and NIGP #. A join on PO number, or on name plus postal code, is possible in principle. | file headers | Whether PO numbers use the same format on both sides was not tested. A sampling attempt timed out |

## 3. Workload

| Item | Declaration |
|---|---|
| Research question | Can eVA behavioral archetypes be attached to Virginia corpus vendors so they act as an evaluation lens on the three-model comparison? Can display labels and dated reference attributes be produced without adding bytes to the sorted engine path? |
| Logical owner | 05 perspectives / AIM. Reference builders are inputs to extract, not engines. |
| Layer contract | No SJE is read or written. No engine consumes these outputs for accounting. They are reference data and analytical sidecars. |
| Process | Two bounded, single-threaded Scala processes. No new sort. No pass boundary added to the financial path. |

### 3.1 NIGP label table (decorates extract output)

| Field | Declaration |
|---|---|
| Producer | Corrected `nle`, reading `VA_opendata_FY*.txt` through `PORecordReader` (not `Source.getLines`). |
| Input | `$HOME/workspace/va_fresh_root/VAPOData/VA_opendata_FY*.txt`, about 6.0 GB. [measured] |
| Output | `data/aRefNigpCSV.txt` beside the other `aRef*` tables, so the existing `refPath` mechanism in `ReportingPass` loads it. **[proposed]** |
| Schema | `nigp_code, effective_start_fy, effective_end_fy, description`. One row per (code, description) run. `effective_end_fy` is `9999` for the latest description. **[proposed]** |
| Dated records | A code whose description changes across years yields two rows with adjacent date ranges. A code that never changes yields one row from its first year to `9999`. Dates come from the PO file's fiscal-year file name, not from guessing. **[owner]** (effective dates on targets) |
| Join | Extract adds `commodity_description` to `relationships.csv`, as it adds `agency_description` and `fund_description`. At present the lookup takes the key alone. Date-effective selection is not wired into the join. The table carries the dates so the join can be changed later without changing the table. **[owner]** |
| Size | About 5,500 codes (one year measured, F4). Bytes added to `relationships.csv`: about 30 B per row on 3.87M rows if the header's figure holds, which is about +115 MB (+19% of 609 MB). **[proposed, unmeasured]** |
| Memory | One `LinkedHashMap[code → current run]`, a few thousand entries. |
| Controls | Row count; no code equals `NIGPCODE`; every code seen in `aim_tuples.nigp_code` has a label or is listed as unlabeled; count of records `PORecordReader` rejects, reported. |

**Ordering (revised after the sequential decision):** the table is a persisted reference file in `data/` (like the `aRef*` files).
`nle` runs after `corpus_end` as AIM step A1 and writes it. **The next corpus run's extract reads it and populates the labels.**
The one-run gap I flagged earlier came from starting the lane mid-run, and it no longer applies. Only the live run
`20261203_035700` lacks labels. See [AIM_ORCHESTRATION_GATE.md](AIM_ORCHESTRATION_GATE.md) §5.

**[proposed]** When the file is absent, extract writes an empty `commodity_description`, records `labels_missing=true` in
`extract_metrics.csv`, and does not fail the run.

### 3.2 eVA→VA crosswalk (AIM step A1, after `corpus_end`)

| Field | Declaration |
|---|---|
| Producer | Rewritten `EvaCrosswalk`, reading eVA files with a quote-aware parser. |
| Input | `eVA_opendata/eva_procurement_20{16..27}.csv` (about 11 GB, 12 files) and `VendorMaster_full.csv` (77,153 rows, 7.8 MB). [measured] |
| Output | `eva_crosswalk.csv` with `eva_id, va_vendor_id, effective_start, effective_end, match_method, match_quality, evidence`. Dates make the mapping a dated reference record. **[owner]** |
| Parser | RFC 4180 (`CSVFormat.RFC4180`, as in `standardizeAndSort.apaCsv`), not `split(",")`. F5, F6. |
| Matching policy | **[owner]** Aggressive. Tiers, tried in order, each row tagged with its tier: T1 PO number, if the formats agree on a tested sample. T2 normalized name plus postal code. T3 normalized name alone. T4 token-based fuzzy name (shared-token score above a threshold), best candidate taken. **[proposed]** tiers and threshold. |
| Why aggressive is acceptable | The data is synthetic, so a wrong link costs the evaluation no real-world correctness. A false match gives a vendor another vendor's archetype, which adds noise to the lens. That lowers power and does not create a spurious positive. **[proposed reasoning, untested]** |
| What stays explicit | Each row carries `match_tier`, a score, and the runner-up candidate (or blank). A consumer can filter to T1–T2 for a strict view. Ambiguous matches (one eVA ID to several VA IDs, or the reverse) take the best candidate and are flagged `ambiguous=true`, not resolved by file order as `readVaMaster` does today. Aggressive therefore means broader candidate generation, not hidden joins. |
| Sensitivity check | Once the three-model comparison exists, report the archetype result on T1–T2 only and on all tiers. If the conclusion changes with the tier, the loose tiers are driving it, and that has to be said. |
| Memory | One entry per distinct eVA ID. The VA side is a map from the vendor master. Both small. |
| Placement | Starts when the first extract worker finishes (trigger defined in §5), one instance. Writes to `data/`, not into `REPORT/`. Failure marks `AIM_LANE_FAILED` and never writes `corpus_end_FAILED`. |

## 4. Falsifiers, cheapest first (run before writing the crosswalk design as accepted)

1. **Parser.** Parse one eVA year with RFC 4180 and count rows whose width differs from 44. Expected zero. Also
   re-count how many v1 "IDs" look like IDs. This tests F5/F6 directly.
2. **PO-number overlap, FY2016.** Load FY2016 `PONUMBER` from the PO file (through `PORecordReader`) and
   `Order #` from eVA 2016 (through the corrected parser). Count exact matches, matches after stripping the `-V\d+`
   suffix, and the share with a single unambiguous vendor on each side. If the overlap is near zero, method (1) is
   dropped and the crosswalk stands or falls on name plus postal code.
3. **F7 check.** Re-run `EvaSourcePrep` stats on one eVA year with RFC 4180 and compare the archetype
   assignment to `eva_source_truth.csv`. If assignments differ, the AIM-v1 admission evidence needs a note.
4. **Lane cost.** Time both Scala steps alone on this machine at low priority, not under a running corpus. Until then the
   cost statements in §5 are hypotheses.

## 5. Elapsed time and CCP impact — SUPERSEDED, history only

**Superseded 2026-12-03 (owner):** AIM runs after `corpus_end` and is out of CCP runs. The trigger discussion, the skew analysis
as a trigger problem, and the resource-contention estimates below describe a mid-run lane that will not be built. They are kept
because the measurements (`extract_0` 5 s, spill counts 1/0/366,947, reduce 1–14 s) remain true observations. The live design is
[AIM_ORCHESTRATION_GATE.md](AIM_ORCHESTRATION_GATE.md) §7.

- **Critical path.** Neither process is on it. `nle` has no dependency on any run output (it reads raw PO files).
  The crosswalk reads raw eVA files and the vendor master. Neither waits on posting or on reporting output, so both could start as early as
  the run starts. The trigger at the end of the first extract is the owner's choice to keep them visible, not a dependency.
- **"First extract" may fire almost immediately. [measured, prior run `20261202_082648`]** In `process_metrics.csv`,
  `extract_0` took 5 s, `extract_2` took 2,342 s and `extract_1` took 4,794 s. In that run, "end of first extract" would have fired 5 s
  after extract began, the same as starting at extract start. **The cause of the 5 s is unknown.** I have not checked whether worker 0
  had an empty range or failed to find work, and that run had no `extract_3` in its metrics. Whether the live run shows the same skew is
  unmeasured: my read of its worker logs was cancelled.
  The choice is between three triggers, not two:
  - **First extract to finish.** Simplest, and may mean "at extract start" if one worker finishes in seconds again.
  - **First to finish after a non-trivial amount of work.** At prior-run timing this was `extract_2` at 2,342 s. The threshold is an
    additional rule to define. **[proposed]** Correction (13:15 AZT): `EXTRACT_COMPLETE` holds the **spill-file count**
    (`ReportingReduce` reads it as the number of `spill_0_*` files, line 151), not a row count, so it cannot be used as a rows threshold.
    In the live run it reads 1 (worker 0), 0 (worker 1) and 366,947 (worker 3), and worker 2 is still extracting. The skew has
    repeated, so "end of first extract" fires at, or very near, extract start again.
  - **Last extract to finish.** At prior-run timing, `extract_1` at 4,794 s, about 41 minutes after `extract_2`. The lane then
    runs alongside only `ranges` and `combine` (1,090 s and 1,211 s in that run), not alongside extract.
  The owner's "or last, if small enough" turns on the lane's cost, which is unmeasured (falsifier 4). Until then I can't say which is better.
- **Resources.** Each is one core, streaming. The machine has 4 cores and was at load 6 during my measurement, with
  reporting at `--workers 4`. During extract and reduce the lane takes a core from CPU-bound work, which I estimate at up to 25% of
  those stages' capacity. **[proposed, unmeasured]** Reads add about 6 GB (`nle`, if run in the lane) and 11 GB
  (crosswalk) beside roughly 97 GB for the reporting inputs. [measured sizes]
- **CCP.** **[owner, 2026-12-03 13:35 AZT]** AIM is out of CCP runs, so the lane does not run in them and its cost never enters a
  cost curve. This replaces the earlier plan to compare CCP runs with and without the lane. In AIM runs the lane still records
  `aim_start`/`aim_end` stamps and the number of overlapping reporting workers. The owner's earlier view that the files are small
  enough to make the impact negligible was not measured, and now does not need to be. See
  [AIM_ORCHESTRATION_GATE.md](AIM_ORCHESTRATION_GATE.md) §6 for the part this does not cover: the `aim_*` writers inside extract.
- **Ranges.** The owner states the `ranges` process is removed. The working-tree
  [`run_reporting.sh`](../../../scripts/run_reporting.sh) still calls it (`run_main ranges`, line 194). Its uncommitted diff
  turns extract and reduce into one pipeline per worker, so workers finish extract at different times. This is why the trigger
  needs a rule that fires once (O3). In the prior run `ranges` took 1,090 s and `combine` 1,211 s. Reduce took 1 to 14 s per worker.
  Reduce is therefore not a useful trigger: it is almost instant, and it comes right after each worker's extract.

## 6. What this does not establish

- No crosswalk quality result. v1's 1.1% is a parse artifact (F6), so it is not evidence about name matching.
- No claim that `aim_by_*` views should be removed. That is a separate decision on the engine-versus-platform rule, not made here.
- No effect on measured financial results. No SJE, posting or sort contract changes.
- No Python is proposed. The one `python3` read in F5 was a read-only width count on a file head.

## 7. Open questions for the owner (all resolved; see the orchestration gate for the live design)

- ~~**O1.**~~ Resolved by the owner: extract populates labels from the persisted file, the next run's extract fills them, and an empty first run is acceptable (§3.1).
- ~~**O2.**~~ Resolved by the owner: AIM is out of CCP runs. The corpus run keeps producing the `aim_*` files and labels, so CCP runs carry them. Comparability note in the orchestration gate §6.
- ~~**O3.**~~ Resolved by the owner: AIM starts after `corpus_end`, so there is no mid-run trigger to choose.
- ~~**O4.**~~ Resolved by the owner: matching is aggressive. Tier tags (§3.2) keep it auditable.

## 8. Work order once `corpus_end` is stamped

1. Falsifiers 1, 2 and 3 (read-only, one year, nothing in the engine path).
2. Correct `NigpLabelExtract` to use `PORecordReader` and write dated rows; add a regression test with a multi-line record and the blank-first-line header.
3. Rewrite `EvaCrosswalk` parsing and matching per §3.2, with tests for quoted commas and ambiguous matches.
4. Add the extract-side `commodity_description` lookup in `ReportingPass`; run the unchanged baseline fixture and compare controls.
5. Write `scripts/run_aim.sh` (orchestration gate §10). No mid-run trigger is added to the reporting script.
6. Record F7 and the capability notes in the audit register, and update this track's `STATUS.md`.
