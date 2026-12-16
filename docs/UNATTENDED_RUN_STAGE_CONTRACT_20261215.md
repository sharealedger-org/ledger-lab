# Unattended run: stage and receipt contract (work item B)

Author: Bob. Mode 1 (Build). Written 2026-12-15 (Phoenix time) after A2 and A3. This page fixes what `scripts/run_unattended.sh` must do and
what it must leave behind. It extends [`UNATTENDED_FULL_RUN_PLAN_20261215.md`](UNATTENDED_FULL_RUN_PLAN_20261215.md) §3 and §5 and the
[`ENRICHED_CORPUS_PLAN_20261215.md`](ENRICHED_CORPUS_PLAN_20261215.md) work order. It adds no financial logic and no physical pass.

## 1. Owner decisions recorded here (2026-12-15)

1. **Stage 7c reduce is approved** as one `5w` process per view, eight processes (A, B, C, D, E, F, G, R), each independent. A, C, D, F and G
   merge sorted partial runs; B, E and R concatenate range files. Worker count per view is **1**. Scope: they start when every extract
   commits, run alongside `5r`, and share the admission slots. Partial-run merge fan-in is bounded by `--mergeFanIn` (default 512 in `5w`).
2. **Views F and G are produced in parallel with the other views for the next run** (partials plus `5w`), not left to the single pass.
3. **Taxpayer type list:** the list proposed in `ENRICHED_CORPUS_PLAN_20261215.md` §4 is accepted.
4. **Expanded layout** (`--ilLayout expanded`) is used for the next run, because the synthetic population was redefined.
5. **Disk:** the owner authorized clearing disk to a 400 GB free budget for the next run. 422 GiB free after deleting the 12-15 Virginia run's `output_full/*.generations` directories (free space rose from 237 to 422 GiB, about 185 GiB). Those directories held the run's real files: the `FY03` to `FY16` and `VIEWS` entries in `output_full/` are symlinks into them and **now dangle**. The committed evidence (`data/test_evidence/.../virginia/run/`, commit `740afd7`) is the only record of that run's results. I deleted without first listing candidates for the owner.

## 2. Stage ids, receipts and gates

Every stage writes under `workRoot/stages/<id>/`: `STARTED` (epoch and local time), then exactly one of `COMPLETE` or `FAILED` (epoch, exit
code, log path). `RUN_COMPLETE` is written only when every required stage has `COMPLETE` and no `FAILED` exists. A failed stage stops new
starts; running steps finish.

| Stage id | Runs | Starts when | Parallel shape | `COMPLETE` requires |
|---|---|---|---|---|
| `preflight` | disk, JDK, git commit, profile, manifests | launch | 1 | all checks pass |
| `compile` | `sbt compile` once, exports `VA_PIPELINE_CLASSPATH` | preflight | 1 | classpath file present |
| `enrich_generate` | enrichment generator (item D, **not built**; the driver does not write this stage yet) | compile | by year | generation receipt |
| `enrich_verify` | (item D, not built) replacement and reproduction controls, must-fail fixture | each year's generation | by year | controls PASS |
| `prep` (`prep-<yy>` per year) | `ttl,2p,2m` with `--monthlyJournalPartitions N` | compile (until D exists) | years concurrent, `lanes` wide | year's partition catalog |
| `post` | `run_monthly_segment_posting.sh` per range | all years' prep catalogs | ranges, `lanes` wide | each range's `posted_months.csv` |
| `extract` | `run_monthly_cutoff_reporting.sh` with `VA_REPORTING_PHASE=extract`, then `run_reporting.sh --phase extract --partitionPlan` | every range's `posted_months.csv` (per-range wait, A3; overlap not yet built) | partitions, `lanes` wide | `EXTRACT_COMPLETE` and `view_control.csv` per partition, then `EXTRACTS_COMPLETE` (report directory still `report/run.attempt`) |
| `report` | the same scripts with `VA_REPORTING_PHASE=reduce` (`--phase reduce`): `5w --view <v>` for A..G and R, plus `5r` for `cross_vendor_totals.csv` | `EXTRACTS_COMPLETE` | 8 `5w` processes at 1 worker each, concurrent with `5r` | `VIEW_<v>_COMPLETE` x8 and `REPORT_COMPLETE`; `report/run.attempt` renamed to `report/run` |

Before 2026-12-16 `extract` was one stage that included the views and the reduce (the dashboards' "Reporting and views" row). The split moves a receipt boundary only: `report` begins when the last extract commits, which is when the views began before, so no pass is added and no overlap is lost.
| `controls` | ties to posted control totals and the audit file | views and reduce | 1 | all PASS |
| `evidence` | hash list of every output, run summary | controls | 1 | `RUN_COMPLETE` |

Critical path (AGENTS.md question 1): prep per year, then posting per range, then the slowest extract, then the slowest `5w` view. The
barriers that remain are the ones the data requires: posting needs every year's prep for its range's months (a range spans years); each `5w`
view needs every extract. Per-view and `5r` receipts are not separate driver stages: the `extract` stage covers them and their metrics are in `report/run/process_metrics.csv`. The earlier batch-level `STATUS == complete` wait is replaced by a per-range wait (A3), but the plan is still assembled whole before `run_reporting.sh` starts, so **extract does not yet overlap posting**; that needs an incremental plan in `run_reporting.sh` (open). What can start before an upstream stage ends:
a range's extract as soon as that range commits; `5w` for B, E and R could start per boundary, but they are concatenations and finish in
seconds, so they are not split.

## 3. Receipts

| File | Written by | Content |
|---|---|---|
| `stages/<id>/{STARTED,COMPLETE,FAILED}` | driver | epoch, local time, rc, log path |
| `launch_receipt.txt` | `preflight` | commit, dirty-file count, jar sha256, script hashes, profile name, manifests verified, free disk |
| `pass_plan_observed.csv` | `evidence` (`pass_plan_observed` in `run_unattended.sh`) | per job group (`prep`, `monthly_ipid`, `extract`, `view`, `reduce`): jobs, max concurrent, first start, last end, wall, summed job seconds, non-zero rc, peak RSS (from `process_metrics.csv`), extract `rows_read` (from the extract `RESULT` lines) and extract spill bytes (`partials` plus `spill_all.csv`). Start and end come from the admission events at 1 s resolution. Reads below the engine and sort-run counts are **not** instrumented |
| `run_config.txt`, `reporting_source_sha256.txt` | `run_reporting.sh` | options, engine launch mode, hashes of reporting sources (now include `PartitionViews`, `PartitionViewReduce`, `CKBViews`) |
| `VIEW_<v>_COMPLETE` | `5w` | rows, total, number of extracts |
| `view_control.csv` | each extract | survival, events, event-record and payment totals and row counts |
| `RUN_COMPLETE` | driver | written last |

## 4. Profile file

A profile is a `key=value` text file, one key per line, no logic. Required keys:

```
name=<profile name>
dataRoot=<absolute path to VARawFiles/VAPOData/aRef* layout>
workRoot=<absolute path, must not exist>
years=03,04,...,16
ranges=<IPID range count, 1..64>
lanes=<concurrent lanes, 1..16>
viewPartialKeys=<bounded partial-key capacity, 1..999999999>
minFreeGiB=<disk floor checked at preflight and between stages>
ilLayout=expanded
```

`workRoot` and `dataRoot` come from the command line and override the file. Disk and profile values for the full corpus are **not**
inferred from earlier runs: the full-corpus profile needs the owner's values for `ranges`, `lanes`, `viewPartialKeys` and `minFreeGiB`.
`scripts/run_unattended.sh` reads this file (awk lookup, bash 3.2 safe) and also accepts `ttlType`. It requires `--profile --dataRoot --workRoot --identityMap --receipt --rangeRefs` and exports `VA_RUN_ROOT=workRoot`. A bounded fixture profile ran to `RUN_COMPLETE` (2026-12-15, `session-run.tmp/unattended_fixture_20261215/`); no full-corpus profile exists. Dashboard support for `VA_RUN_ROOT` is not built yet.

## 5. Controls and must-fail cases (existing and new)

| Control | Where | Must-fail case |
|---|---|---|
| Extract totals tie to `view_control.csv` | `5w` | `PartitionViewsSpec`: changed payment total publishes nothing |
| Uncommitted extract refused | `5w` | `PartitionViewsSpec`: `EXTRACT_COMPLETE` removed |
| Extract ranges ascending by vendor | `5w` B, E, R | `PartitionViewsSpec`: reversed extract order |
| Partial-run fan-in bound | `5w` | `PartitionViewsSpec`: `mergeFanIn=1` |
| `--vendorViews` needs `--viewPartialKeys` | `ReportingPass`, `run_reporting.sh` | `PartitionViewsSpec` and shell check |
| Range commit gate | `run_monthly_cutoff_reporting.sh` | wait timeout, failed batch (shell checks, 2026-12-15) |
| Partitioned views equal single pass byte for byte | `PartitionViewsSpec` | by construction, two partial-key capacities |

## 6. Physical-pass accounting (AGENTS.md Corpus Launch Gate)

Added passes: **none.** `PartitionViews` receives the movement rows `ReportingPass` already reads, in the same loop, once. The partials are
written during that read, so they are part of the extract's output, not a re-read of detail. `5w` reads partial runs, not transactions.
**Spill:** partial runs, bounded by `viewPartialKeys` per view per extract. **Observed once on a bounded run through the driver (below).** On the 400-component, four-year fixture the extract spill was 262,144 bytes in total over 8 extracts and 104,682 input rows, peak extract RSS was 457 MB and `5w` peak RSS 80 MB (`pass_plan_observed.csv`, 2026-12-15 13:24 AZT). That is a fixture-scale observation, not a full-corpus claim, and it does not count transaction-detail reads inside the engine; the "no added physical pass" statement remains a design claim backed by the fact that `PartitionViews` has no reader of its own.

## 7. Bounded tests (work item E, 2026-12-15)

[`scripts/test_unattended_parallel.sh`](../scripts/test_unattended_parallel.sh) with the committed fixture
[`data/test_fixtures/unattended_parallel_v1/`](../data/test_fixtures/unattended_parallel_v1) (400 components, FY2031 to FY2034, 8 ranges, 4 lanes).
Result on 2026-12-15 (commit `9e5afe2` plus uncommitted work, 12 dirty files): **all 10 checks PASS.**

| Check | Result |
|---|---|
| Driver reaches `RUN_COMPLETE`, rc 0 | pass |
| Overlap from admission receipts: prep 4, posting 4, extract 4 concurrent | pass |
| Eight view files equal a single-JVM `5v` over the same committed inputs, byte for byte | pass, 8 of 8 |
| F prior-year columns filled for three later years; first-time vendors in the first year | pass (200) |
| `pass_plan_observed.csv` has all five groups | pass |
| Must-fail: a wrapper deletes range 3's `posted_months.csv`; driver exits 1, writes `stages/extract/FAILED`, no `RUN_COMPLETE`, extract log names range 3 | pass |

Limits: the fixture has one agency, so F and G have four rows each (one per year), and the prior-year and first-time logic is checked across years but not across agencies. The must-fail case removes a commit receipt through a wrapper in a copy of `scripts/`; the production scripts are unchanged. The existing `scripts/run_repo_fixture_smoke_test.sh` also passes (exit 0). The test took about 4 minutes (13:18 to 13:22 AZT) with generation skipped, compile included. The test used one set of generated inputs; the identity map is the 11-16 file, not verified against generated IDs.

## 8. Enrichment stages `enrich_generate` and `enrich_verify` (work item D)

**2026-12-15. Owner approved the new generation pass in the message of 22:13 UTC ("I agree to the new generation pass ... run with the full corpus run, as a single script").** Mode 1. Design only until the Scala below exists; status is recorded in section 8.9.

### 8.1 Placement and pass accounting

| Stage | Process | Reads | Writes | Parallelism | New physical pass |
|---|---|---|---|---|---|
| `enrich_generate` | Scala `EnrichVirginia generate`, one JVM per fiscal year | the original `VARawFiles/*` for that year, once, sequentially | enriched `VARawFiles`, `audit/`, `party_inputs/`, `original_files.csv` | years concurrent under shared admission (`lanes`) | **Yes, approved 2026-12-15:** one sequential read of each original expenditure and revenue file, one write of the enriched file |
| `enrich_verify` | Scala `EnrichVirginia verify`, one JVM per fiscal year | enriched files, audit files, `original_files.csv` | `enrich_controls.csv`, `ENRICH_VERIFIED` | years concurrent | A re-read of the **enriched** and audit files only. It does not re-read the original Virginia files (their SHA-256 is taken during generation). This verification read is a pass the owner should see in the pass plan |

`prep-<yy>` waits for that year's `ENRICH_VERIFIED`. Years do not wait for each other. PO files and reference files are not rewritten: `VAPOData` and `aRef*.txt` are linked into the enriched root, so real-party rows reach the engine unchanged.

### 8.2 Which rows are replaced (owner scope, enriched plan section 9 item 3)

- **Expenditure:** rows whose `VENDOR_NAME` is a payroll batch name (`PAYROLL`, `PAY ROLL`, as in `SyntheticPayrollPrep.isPayrollRow`).
- **Revenue:** rows whose `SOURCE` is one of the high-signal tax and deed labels in `SyntheticRevenuePrep.remitterClass`.
- **Everything else is kept unchanged and counted** in the per-year `enrich_receipt_<year>.csv` (`kept` and `replaced` counts per file). Rows outside the scope above that have no real party go to the owner before replacement; the receipt lists the counts so the owner can decide.

### 8.3 Replacement rule (v1) and its provenance

Each replaced row becomes `n` rows, `n = clamp(ceil(|amount| / band), 1, maxSplit)`. Amounts are `floor(amount / n)` to cents, with the last row taking the remainder, so the parts sum to the original amount exactly (negative and zero amounts included). Each part is assigned a stable party id from a pool keyed by `(namespace, agency, class)`: slot chosen by `SHA-256(seed | audit key | part)`, restricted to slots active in that fiscal year. A slot's active window (entry year, length) comes from a hash of the slot, which produces entry and exit across years. Ids are `StablePartyIdentity.opaque(...)` values in the common `v` plus 36 digits shape.

**Every parameter in v1 is invented, not fitted to Virginia** (`band`, `maxSplit`, pool sizes, window lengths). The owner decision asks for variability fitted to the data; that fitting step is **not built** and each parameter is written to the receipt as `invented`. Row sizes are equal parts, not heavy-tailed.

### 8.4 Files

Under `enrichedRoot/`:

- `VARawFiles/<dir>/<file>`: same names and order as the original. Unchanged rows are byte-identical. A replaced row is replaced in place by its parts. Only `AMOUNT` differs from the original; every other field is the original value. The APA schema stays 9 and 7 columns, so **no flag column exists in the source CSV**.
- `audit/<dir>/<file>.audit.csv`: one row per replaced original: `audit_key, source_file, source_ordinal, original_sha256, original_row (full raw line, quoted), original_amount, agency, object_or_source, month, rule, seed, part_count, first_output_ordinal, part_amounts, party_ids`.
- `party_inputs/VARawFiles/<dir>/<file>.ids`: one line per data line of the enriched file, in order. A generated row has its party id; an original row has `-`. This is the row-level generated flag and is how the id reaches the engine.
- `original_files.csv`: path, bytes, SHA-256 of each original file and of each enriched file, written during generation.
- `enrich_receipt_<year>.csv`: per-year counts (originals read, replaced, kept, rows written), the rule version and seed, and each parameter marked `invented`.

**Traceability carriage:** the SJE source locator (`SRC1:<file>:<row>`) joins an engine row to its enriched output ordinal, and the audit file's `first_output_ordinal` and `part_count` join that to the audit key. The crosswalk records generated ids as kind `generated_party` with the rule and seed. A generated row's SJE can therefore be traced to its audit row, and filtering on the `generated_party` kind leaves the original rows.

### 8.5 Engine change (the only change to mainline financial code)

`standardizeAndSort` accepts an optional `--partyInputs ROOT`. When absent, behavior is unchanged. When present, each expenditure and revenue source row reads the next line of its `.ids` file by ordinal (the file must have one line for every data line; `-` means resolve as before, any other value is the party id). The id replaces the instrument id exactly as `remitterInputs` does for revenue today. `run_pipeline.sh` passes `--partyInputs` through when `VA_PARTY_INPUTS` is set.

### 8.6 Controls, all in Scala

1. **Sum control:** for every audit row, the part amounts in the enriched file sum to `original_amount`; and for every enriched file, totals by `(agency, object or source, fund, month)` equal the totals recorded for the original file during generation.
2. **Reproduction control:** the enriched file with each part group replaced by its audit `original_row`, and unchanged rows left as they are, reproduces a file whose SHA-256 equals the original recorded in `original_files.csv`. That hash is taken by the generation process from the bytes it read. Comparing it with an independent catalog (`source_catalog.csv`) is **not built** (section 8.9 item 7).
3. **Added-rows control:** removing every row whose `.ids` line is not `-` leaves exactly the rows that were kept unchanged.
4. **Balance:** the engine builds each generated row into a balanced journal pair; the existing posting and financial-check controls are the balance control. There is no separate balance check in `EnrichVirginia`.

**Must-fail fixtures (Scala spec):** an altered part amount fails control 1; a dropped audit row fails control 2; an `.ids` line changed to `-` for a generated row fails control 3.

### 8.7 Identity map and manifests for Virginia in the expanded layout

The expanded layout needs the identity map, a generation hash receipt and a vendor master for the data root. For Virginia the data root is the enriched root, and `enrich_generate` writes `GENERATION_COMPLETE` and the hash receipt for it. The driver's preflight currently requires `manifest.csv` and `synthetic_assignments.csv`; a Virginia variant is **not built yet** (section 8.9).

### 8.8 Dependencies this design does not settle

- Whether the reporting reference files (vendor master, contract and remitter dimensions, range references) need an entry for each generated party id. The synthetic corpus writes them; Virginia has none of this today. A bounded fixture run must answer it before launch.
- The effect of party ids that were previously typed-fallback ids (`PB`, `RS` prefixes) on views that group by instrument class.

### 8.9 Status (2026-12-15 16:40 AZT)

**Built and tested on bounded fixtures only. Nothing has been run on Virginia data.**

- **Scala:** `EnrichVirginia` (core: classify, split, party ids, audit rows), `EnrichVirginiaRun` (`--mode generate|verify`, three controls), and `--partyInputs` in `standardizeAndSort` (TTL only; absent means unchanged). The crosswalk validator accepts the `generated_party` kind only with namespace `enrich-virginia` and rule `enrich_virginia_v1`.
- **Specs:** `EnrichVirginiaSpec` (8 tests: byte preservation with BOM, CRLF, quoted amount and no final newline; exact sums for negative, zero and one-cent amounts; deterministic ids; the three must-fail cases) and `EnrichVirginiaTtlSpec` (2 tests: generated ids reach the SJE rows, amounts by family tie to the unenriched run, journals balance, a short `.ids` file fails TTL, a forged crosswalk entry fails validation). All 10 pass.
- **Driver:** profile `enrich=true` (optional `enrichSeed`, `vendorMaster`). Stage `enrich-<yy>` runs generate then verify per year under the shared admission budget, then `prep-<yy>` reads the enriched files with `--partyInputs`. `scripts/run_pipeline.sh` gained `--partyInputs`. In enrich mode the preflight needs only `aRef*CSV.txt` and a vendor master, `--receipt` and `--rangeRefs` are not used, and every range gets `-` for its reference files.
- **Bounded fixture run:** `data/test_fixtures/enrich_virginia_v1/` (two fiscal years, 22 files, 4 ranges, 4 lanes), run through `scripts/run_unattended.sh` to `RUN_COMPLETE`. FY2003: 225 replaced rows, 295 kept; FY2004: 231 and 289; all controls PASS for both years. Views are written (payment totals 72 rows, sum 28,949,775.51, equal to the sum of absolute original amounts).

**Not done, stated plainly:**

1. **Replacement parameters are invented, not fitted to Virginia** (section 8.3). The owner decision asks for variability fitted to the real data. That fitting is not built. Every parameter is marked `invented` in the receipt.
2. **The PAYROLL rule matches the exact word `PAYROLL` (or `PAY ROLL`) only.** In the Virginia July 2013 file (650,500 rows), 40,929 rows have that exact vendor name; a further 30,960 rows are named like `HR Payroll 2013 SW 12 0` and are **not** matched. Other no-party rows exist (`JOURNAL VOUCHER` 44,127, `USAGE COST` 39,101, `LABOR COST` 31,116, `AGENCY TRANSACTION VOUCHER` 23,315, `ADJUSTING JOURNAL`, `BURDEN COST`) and are **not** replaced. **Owner decision needed on scope** (enriched plan section 9 item 3 says those go to the owner first).
3. **Revenue labels:** the tax and deed labels in `SyntheticRevenuePrep.remitterClass` are matched. In the same month, 1,401 + 1,453 deed rows, 139 individual income tax and a few others. The Virginia files carry `FORFEITURES` as the most common label; it is not replaced.
4. **Size and time on Virginia are unmeasured.** The generator reads each file sequentially and holds only the audit rows in memory during verification; at Virginia scale a year's audit file may be large. First full-size timing is a launch-gate item.
5. **Reporting reference files:** no per-range vendor, contract or remitter dimensions exist for Virginia, so every range receives `-`. The fixture run completes without them; whether the views that group by instrument class need them at full scale is untested (section 8.8).
6. **Virginia expanded layout:** the committed identity map is the 11-16 file and was not checked against Virginia IDs; the enrich-mode preflight does not verify a source manifest for Virginia (`manifest.csv` and `synthetic_assignments.csv` do not exist for it). Plan item 7 (verify manifests: Virginia source, audit file, assignments) is open.
7. The original-file hash is taken during generation. It is not compared with `source_catalog.csv` in this version.

## 9. Relaunch (mode 1, 2026-12-16)

`run_unattended.sh --workRoot EXISTING --relaunch sje|post|extract|report [--only YY,YY] [--fresh true]` runs the named stage and every later stage again over an existing run. It takes the same profile, data root, identity map and receipt arguments as the first launch.

**What it reuses (no new physical pass).** Only committed outputs: the SJE catalogs (`prep/FY<yy>/monthly_journal`), the posted ranges (`post/monthly/<r>/posted_months.csv`) and the committed partition extracts (`EXTRACT_COMPLETE`). Nothing reads transaction or ledger detail that the first launch did not read. The admission directory is kept: the relaunch joins the recorded budget (inherited mode), so slot events accumulate in one place.

| Relaunch | Needs COMPLETE | Default (no `--fresh`) | `--fresh true` / `--only` |
|---|---|---|---|
| `sje` | nothing | redo every year whose `prep-<yy>` is not COMPLETE; an incomplete `enrich-<yy>` is regenerated with it | `--only YY` redoes those years even when COMPLETE (prep only); `--fresh true` also regenerates their enrichment. Posting, extract and report restart from empty |
| `post` | all `prep-<yy>` | resume: ranges with `posted_months.csv` are kept, others are removed and posted again (`VA_POSTING_RESUME=1`; window must match) | `--fresh true` deletes `post/monthly` and posts all ranges. Extract and report restart from empty |
| `extract` | `post` | resume: partitions with `EXTRACT_COMPLETE` are kept, others are cleared and rerun; the plan must equal the earlier plan | `--fresh true` deletes `report/run*` and extracts all. Report reruns |
| `report` | `extract` | refused when `report` is COMPLETE (add `--fresh true`); after a failure it reruns | the earlier view and `5r` outputs move to `report/run.attempt/reduce_prior_<epoch>/`; the committed extracts are read, not rebuilt |

**Receipts.** Every receipt of the named stage and of every later stage (`STARTED`, `COMPLETE`, `FAILED`, the log, `fail/*.fail`, `RUN_COMPLETE`, `RUN_STOPPED`, `launch_receipt.txt`, `script_sha256.txt`) is renamed `<name>.prior_<epoch>`. None is deleted. The new `launch_receipt.txt` carries `relaunch=`, `relaunch_epoch=`, `relaunch_only=`, `relaunch_fresh=` and `relaunch_prior_receipt=`, and the script hashes are recomputed, so a relaunch under changed scripts has its own identity. The dashboards read the same receipt shapes; `Reporting and views` reads both `extract` and `report`.

**What is deleted.** Only outputs that would be rebuilt from an input the relaunch changed: `post/monthly` when an upstream year is redone or `--fresh` post is chosen, `report/run*` and its plan when extract is redone, an enrichment year's `enriched/FY<yy>` when it is regenerated. The driver refuses to delete outside `workRoot`.

**Refusals.** A live `RUN_PID` or a Java process whose command line names the run root; an upstream stage that is not COMPLETE; years or ranges that differ from the first launch; a stage that is already COMPLETE without `--fresh true` (or `--only` for sje).

**Start gate.** A relaunch checks free disk against `minFreeGiB`, not `minStartGiB`: the run's earlier outputs are already on disk and the start gate exists to protect a new run.

**Limits, stated plainly.** (1) A redone SJE year changes the catalogs, so posting, extract and report restart from empty; there is no per-year partial post. (2) The reduce reads the extract partials: a changed `viewPartialKeys` needs `--relaunch extract --fresh true`. (3) The test (`scripts/test_unattended_relaunch.sh`) runs on the two-year enrich fixture only; nothing has been relaunched on Virginia data.
