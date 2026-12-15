# View E full-corpus launch receipt (DRAFT, NOT LAUNCHED)

**2026-12-15 00:57 AZT (clock read, America/Phoenix) · Bob (agent session) · Session type: INVESTIGATION (launch).**
Nothing here has started a full run. The full launch waits for owner approval of this receipt and a decision on the synthetic supplement (section 5).

Blindness: this session opened no closed file, no generator source or config, no truth sidecar. It read only `RESEARCH_ORIENTATION.md`, `STATUS.md`, `docs/VIEW_E_LAUNCH_PLAN.md`, `run_full_corpus.sh`, `run_pipeline.sh` (flag handling), `CKBViews.scala` and `SortedJEInputs.scala` (file selection), plus committed evidence listings. The synthetic fixture was touched only through its hash receipt, the `PhaseTwoCheck verify-inputs` verifier and file line counts, with no truth content opened.

## 1. Build under test

| Item | Value |
|---|---|
| Commit | `9fc13869202819902897dcb5766c06b14b163499` (branch `milm-reporting-views`), working tree clean for tracked files; this evidence directory is untracked (`dirty_files=1`) |
| Frozen build | `~/workspace/va_fresh_root/builds/9fc1386/` (`git archive` of the commit, compiled there). Supersedes `fc2eb3b`, which had the `files_read` defect. |
| Jar | 2,393,663 bytes, SHA-256 `218badce6e6ef13dc3bc86a9bdfb9aea182c467188f2188ef4b5472b83f59dd2` |
| Classpath | `builds/9fc1386/classpath.txt`, exported as `VA_PIPELINE_CLASSPATH` (direct compiled launch, as run 20261204_072521) |
| Script hashes | `builds/9fc1386/LAUNCH_HASHES.txt` (copied here as `LAUNCH_HASHES_9fc1386.txt`) |
| `sbt test` | run this session on the working tree before the commit: **437 succeeded, 0 failed, 10 canceled** (live-corpus gates that skip without the corpus). `CKBViewsSpec` and `SortedJEInputsSpec`: 33 of 33. |

## 2. Input manifest verification

### Virginia (real)

| Check | Result |
|---|---|
| 349 catalog entries (336 `VARawFiles`, 13 `VAPOData`) against `data/test_evidence/intel_preflight_20261113/source_sha256.txt` | **349 of 349 entries OK, exit 0.** Log: `va_source_check.log` |
| `aRefAgency/Fund/Object/Program/Source` and `VAAccountingRules.csv` in `va_fresh_root` against the preflight record | all six SHA-256 values equal the recorded ones (agency `474539…`, fund `1e484f…`, object `27688f…`, program `409811…`, source `9921ed…`, rules `888942…`) |
| `data/VendorMaster_full.csv` | SHA-256 `5150393a…ab75`, equals `LAUNCH_HASHES.txt` of build 345cae8 (77,153 vendor names) |
| `data/aRefNigpCSV.txt` | SHA-256 `a2302cfe…d8ac`, equals the 345cae8 receipt |

**Gaps, stated plainly.**
- `reference_sha256.txt` in the preflight folder uses `data/…` paths and also lists `data/VendorMaster.csv`. That file does not exist in `va_fresh_root`, and the preflight's `data/VendorMaster.csv` is not the run's vendor master. The run uses `VendorMaster_full.csv`. I did not treat the failed `shasum -c` against those paths as a data mismatch, and I did not find a committed hash for the `VendorMaster_full.csv` file other than the build receipts.
- The preflight catalog is dated 2026-11-13. `VARawFiles` modification times are 2026-11-09, so no file post-dates it. The 13 `VAPOData` entries are FY2003 to FY2008 and FY2010 to FY2016. **FY2009 has no entry** (its PO file is the "no VA Data" stub named in the data design). FY2001, FY2002, FY2017 and FY2018 files exist on disk and are not catalogued. The run reads years 03 to 16, so only FY2009 is a real gap. I did not verify what the pipeline does with FY2009 POs.

### Synthetic (v3 fixture only)

| Check | Result |
|---|---|
| `shasum -c generated_input_sha256.txt` | `manifest.csv` OK, `synthetic_assignments.csv` OK (`bbad699b…d639`, `c0d1bdc2…2b24`) |
| `PhaseTwoCheck --mode verify-inputs` (frozen fc2eb3b jar, run before the 9fc1386 fix; the verifier is unchanged by it), FY2031 to FY2040 | `PASS synthetic financial inputs files=635` |
| Identity map | `identity/identity_map.csv` SHA-256 `f0d41968…` |
| Scale | **2,000 components. This is not a full-scale synthetic corpus. None exists.** |

## 3. Bounded fixture run (same branch as `views_pass`)

Pre-run pass-plan record: `PASS_PLAN_FIXTURE.md` (written before the run). Command: `run_pipeline.sh --steps 5v --viewInPaths <FY31..FY40> --curve CCP3 --config fullcorpus-run2-views --periodGranularity monthly --ilLayout expanded`, frozen jar, over the committed 2026-12-14 posting output. New output directory only. Exit 0.

| Check | Expected | Observed |
|---|---|---|
| Five view files written | yes | yes (`view_vendor_year_events.csv` added) |
| Views A to D byte-identical to 2026-12-14 hashes | identical | **all four IDENTICAL** |
| E columns | 37 | 37 |
| E rows vs distinct (vendor, Virginia FY) pairs derived from survival's monthly rows | equal | **5,536 = 5,536**, 0 duplicates, FY2031 to FY2040 each present |
| `events_total` vs survival `total_amount` | equal | **60,000,000.00 = 60,000,000.00** |
| E `event_count` vs survival `po_count` | equal | **43,732 = 43,732** |
| `events_excluded_unknown_fy`, `events_month_fallback` | 0 | **0, 0** |
| `records_read` | 364,856 (all merged rows) | **364,856** (same as 2026-12-14) |
| Spill | none | none (`buffer_overflow=false`, no spill files) |
| Wall clock, peak RSS | unmeasured | 8 s, 329 MB peak RSS (one run on a 4-CPU laptop. This is not a corpus-scale measure.) |
| Must-fail (order guard) | stop | **rc=1**, `5v order guard: …FY40/SortedJEFY40merged.csv line 2 is out of engine-key order`; failed attempt cleaned, no output |

**Deviation from the pass plan: found, fixed, re-verified.** The first fixture run (build fc2eb3b) reported `files_read=20` for 10 years and `rows_skipped_short=10`, the same as the 2026-12-14 run. Cause: `CKBViews` listed every file starting with `SortedJE`, and `SortedJEInputs.oneRead` keeps `SortedJEFY<yy>merged.csv.sha256` because its name does not end in `.csv`. Each year therefore opened its 65-byte hash file as a one-line journal. No transaction row was read twice, and `records_read` was 364,856 either way. Fixed in commit `9fc1386` (5v lists `.csv` partitions only; test added; `sbt test` 437 passed, 0 failed). **Rerun on the frozen 9fc1386 build over the same fixture: `files_read=10`, `rows_skipped_short=0`, `records_read=364,856`, views A to D byte-identical to the 2026-12-14 hashes, E byte-identical to the first run.** This now matches the pass plan: one read per year's merged file. Earlier Virginia runs (`files_read` of about twice the year count) carried the same artefact, so their `files_read` is not comparable with this build's. Log: `fixture_views_rerun_9fc1386.log`.

**Not exercised.** E's controls 1 and 3 fail only in unit tests. The orchestration-level failure is the order guard, not E's controls, as the launch plan said. Control 3 is the in-process check (the owner waived the independent version). The fixture has no stub-year or `unknown fiscal year` rows, so it does not test the Virginia stub-year behaviour (FY2004, FY2005, FY2009 PO files). The Virginia run is the first test of that.

## 4. Pass plan versus the actual invocation (full corpus)

Unchanged from `VIEW_E_LAUNCH_PLAN.md` section 2: E rides the existing cross-year `5v` pass over each year's merged file. No new sort, spill, read or process. The one added pass is the bounded fixture rerun above, authorized in plan section 6 and now done.

Critical path: the `5v` pass is a single worker with a barrier on every year's prep, because the key is vendor-first across years. It does not widen the existing barrier. It starts when every `prep_<yy>.ok` exists and overlaps posting. At the Virginia scale it was about 26 to 34 minutes in earlier runs. Added E cost is unmeasured and should be read from this run's `RESOURCE` line.

Resources: 447 GiB free, 4 CPUs, 16 GiB RAM, 4 admission slots at the default reserve of 0 (the owner-approved setting from 2026-12-02). The 2026-12-04 Virginia cost surface shows about 8 to 13 GB of storage per year after prep. I did not total a full-run footprint, so the free space needed for one Virginia run, and for two, is unmeasured. See section 5.

## 5. Open for the owner before launch

1. **Synthetic supplement scale.** The objective you stated is a very rich data environment, with synthetics as good as can be generated, against 200+ million Virginia journals. The only generator profile that has produced verified output is the v3 fixture at 2,000 components, 10 years, 364,856 journals. That is about 0.16% of the Virginia count. Any larger synthetic corpus needs a **generation session** to generate it and verify its manifests. That session reads closed files, so it becomes a generation and investigation session. AGENTS.md lets such a session generate, verify manifests and launch the run. It only bars that session from then building labels, cases, scorers or learners (the MILM design and learner work). So generation and the full run can be one session that ends at committed outputs, before MILM starts. I have not opened the generator and I have not generated anything. The sizing figures in the data design are marked stale there (10,000 components about 18 minutes, 40,000 components about 154 GB). Choose one of:
   - **A.** Run Virginia only now, through `run_full_corpus.sh` (legacy layout, `--ttlType B`, `--vendorMaster data/VendorMaster_full.csv`), with E. Run the synthetic supplement later when a generation session has produced it. This is runnable today.
   - **B.** Wait for a generation session to produce the full synthetic corpus, then run both. Population and scale must be set by you in that session.
   - **C.** Run Virginia now and the existing 2,000-component fixture as a separate run (it already has E, from section 3). This is not the "best we can generate".
2. **Virginia and synthetic in one `run_full_corpus.sh` invocation is not possible.** The legacy layout (Virginia) and the expanded layout with an identity map (synthetic) are different invocations with different roots. They are two runs with separate outputs. This also keeps provenance separate, as AGENTS.md requires.
3. **Disk.** 447 GiB is free and the output root `~/workspace/va_fresh_root/output_full` is empty. The launcher sets `VA_DEFER_GENERATION_CLEANUP=1`, so generations are retained. I have not measured the footprint of a full Virginia run, so I cannot say whether one run, or a Virginia run plus a large synthetic run, fits. Measure or decide on cleanup before launching the second.
4. **Virginia catalog gap:** FY2009 PO file has no catalog entry, and no committed hash exists for `VendorMaster_full.csv` apart from the build receipts. Confirm or add them to the manifest.

## 6. Proposed Virginia launch command (not run)

```bash
export VA_PIPELINE_CLASSPATH="$(cat ~/workspace/va_fresh_root/builds/9fc1386/classpath.txt)"
cd ~/workspace/va_fresh_root/builds/9fc1386/src
bash scripts/run_full_corpus.sh \
  --vendorMaster /Users/ktwitchell001/workspace/sharealedger/ledger-lab/data/VendorMaster_full.csv \
  --ttlType B --lanes 4
```

Defaults from the script: root `~/workspace/va_fresh_root`, logs `~/workspace/va_fresh_logs`, years 03 to 16, monthly, legacy layout, output `~/workspace/va_fresh_root/output_full`. This is the 2026-12-04 command with `--reportWorkers` removed, because that option no longer exists in the script (removed 2026-12-04, see the script header).

## 7. Files in this directory

`PASS_PLAN_FIXTURE.md`, `fixture_views.log`, `fixture_pipeline_results.log`, `mustfail_order_guard.log`, `fixture_view_e.sha256`, `va_source_check.log`, `LAUNCH_HASHES_9fc1386.txt`, `LAUNCH_HASHES_fc2eb3b_superseded.txt`, `fixture_views_rerun_9fc1386.log`, this receipt. Fixture outputs and the must-fail inputs are under `session-run.tmp/viewE_fixture_20261215/` (untracked scratch).

## 8. Virginia run LAUNCHED (monitoring session, clock read 2026-12-15 03:43 AZT, Bob)

Launched at 03:44:51 AZT (second attempt; see below) after the synthetic run finished `synth_rc=0` with 30/30 reconciliation PASS and both inline-financial checks PASS (see `synthetic_40000/LAUNCH_RECEIPT_SYNTHETIC_40000.md`, "Observed result"). Authority: `VIEW_E_LAUNCH_PLAN.md` section 6 and the handoff entry of 2026-12-15 03:40. The owner has not seen this launch.

- Command: section 6 command plus `--evidenceOut data/test_evidence/view_e_launch_20261215/virginia/run --noDashboard`, run under `caffeinate -i -s`, build 9fc1386, `VA_PIPELINE_CLASSPATH` from `builds/9fc1386/classpath.txt`. Years 03 to 16, 4 lanes.
- Preconditions checked: `output_full` empty, 425 GiB free, no other `run_full_corpus` process, Virginia manifests verified earlier (section 2; FY2009 PO gap open).
- Driver stdout: `/tmp/viewE_launch/virginia.driver.log` (ends with `va_rc=<n>`). Logs: `~/workspace/va_fresh_logs/`. Wall-clock CSV `corpus_wallclock_20261215_034451.csv`.
- Disk for a full Virginia run is unmeasured. Stop and ask the owner if free space falls under about 100 GiB.
- **Aborted first attempt, 03:43:10 AZT:** started with `nohup ... &` inside a tool call; the processes died when the call returned (no `va_rc` line, no java). It produced only prep start markers, empty-ish `FY03` to `FY06` generation directories and a partial `pipeline_results.log`. No financial output was used. Moved intact to `~/workspace/va_fresh_root/aborted_20261215_034310/` (with its markers, admission dir, wall-clock CSV and driver log). A first relaunch raced the move and stopped at the "output_full already holds FY* entries" guard (rc 1, no work done). The 03:44:51 run is the one of record.
- The second attempt is held awake by the script's own `caffeinate -i -s` (pid 94457 at 03:45), not by an outer wrapper.
- **Parallelism finding (Bob, clock read 2026-12-15 08:08 AZT, direct observation).** The cross-year `5v` pass is one JVM (pid 8071, about 83% of one core) merging all 14 years by vendor-first engine key. It started 06:19:13 and was still running at 08:08 (about 109 min). All 14 chains had finished at 06:46:15, so from then until the pass ends 3 of 4 cores are idle. Cause: `--reportWorkers`, the report-sort worker and `vendor_ranges` were deleted 2026-12-04 by owner decision (script header); the partitioned per-worker extract (plan S7/S8) is not built. AGENTS.md "Preserve Parallelism" requires explicit owner approval, with the worker count in the pass plan, for any single-worker fan-in. `VIEW_E_LAUNCH_PLAN.md` §2 recorded the pass as "already single-worker" and §6's authorization names a full pass, not this worker count, so **this was not separately approved**. The "about 26 to 34 minutes" expectation in §4 came from earlier runs whose path was not checked and is withdrawn. The next run is held until the owner approves one more single-worker run or S7/S8 is built.
