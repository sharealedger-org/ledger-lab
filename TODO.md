# Ledger Lab To-Do List

> **MIXED, partly CLOSED to AIM development sessions (2026-12-10).** Historical entries in this file name eVA behavioural archetype classes and synthetic-population design. Do not use them as specification; stop at such detail. See the AIM Blindness Rule in AGENTS.md.

Use the [next-session plan](docs/NEXT_SESSION_PLAN.md) for the current queue.
The dated backlog below preserves earlier decisions and open items for review.
- [ ] 2026-12-16 10:20 AZT: **Mode 3 (Scope): settle day one versus day two before any further full-corpus work (owner).** The run `enriched_full_20261216_r2` was stopped mid-posting at the owner's request (see `RUN_STOPPED` in its directory). Start with [Mode 3 scope work](tracks/D-experiment/MODE3_SCOPE.md) and [Day one and day two](tracks/D-experiment/DAY_ONE_DAY_TWO.md) in Track D; follow its reasoning plan in order. Open inside it: check the declared pass plan against extract's SJE re-read; read the CCP plan before relying on it; whether a posted balance is needed on day one as a control; where the Phase 3 back-dating design sits. Do not relaunch until that is agreed. Posting cannot resume in place (`mkdir "$out"` in `run_monthly_segment_posting.sh`); the owner expects to pick up at redoing posting. No mode 3 session builds, runs or edits the engine.
- [ ] 2026-12-16 03:20 AZT: **Dashboard: wall-clock and marker data for the unattended driver (owner request).**
  Context: the HTML dashboard (`scripts/corpus_dashboard_html.sh`, shared reader `scripts/dashboard_full_corpus.sh`) took its header, cards, projection, per-step timings and progress from files that only `run_full_corpus.sh` writes (`corpus_wallclock_<stamp>.csv`, `markers_<stamp>/{prep,chain,il_controls}_<yy>.{ok,fail}`, `run2_prep_fy<yy>.log`, `run2_chain_fy<yy>.log`). `scripts/run_unattended.sh` writes none of them; it writes `stages/<id>/{STARTED,COMPLETE,FAILED}`, `logs/<id>.log`, `stage_starts.csv`, `admission/` and `pass_plan_observed.csv`. Without them, an unattended run loses these dashboard inputs, shown as "—": GL Balance (step 20) and Permutation (step 21) timings, the projection and ETA, the retry count, the exp-month progress bar, and the corpus header (run stamp, build, lanes, vendor master).
  Needed (pick one, owner to decide):
  1. **Dashboard-side mapping only (preferred, no driver change):** read the driver's `stages/` timestamps, `launch_receipt.txt` and `RESULT` lines in `post/monthly/*.log` and `logs/prep-<yy>.log`, and show "—" where the driver does not record a value. Steps 20 and 21 only if the posting scripts log them.
  2. **Driver writes the wall-clock and marker files** in the existing format (`corpus_start`, `corpus_end`, `prep_start_fy<yy>`, `chain_start_fy<yy>`, ...). This changes `run_unattended.sh`, whose script hashes are recorded in each launch receipt (`script_sha256.txt`), so do it between runs, with a fixture run and the test in `scripts/test_unattended_parallel.sh`.
  Do not change the driver while a run is in flight. Run in progress at the time of writing: `va_fresh_root/enriched_full_20261216_r2`.
- [x] 2026-12-16 03:45 AZT (done, checked on the finished bounded fixture and the live run during enrichment and SJE generation; posting and extract not yet seen at full scale): **Dashboard: state the principles and rework the page to follow them (owner direction).** Write the principles at the top of [`docs/CORPUS_DASHBOARD.md`](docs/CORPUS_DASHBOARD.md) (one dashboard shaped by the process, not the driver; header and cards always shown; one overview row per phase with its detail collapsed behind it; detail sections in process order; read-only; "—" for unmeasured values; a change names the process it adds and is checked on a finished and a live run). Then: restore the header and cards for an unattended run; replace the flat stage rows with one row per phase; make enrichment one summary row plus a collapsible section just before the SJE generation and posting section; fold the per-year columns added in `0f3ba43` into the existing SJE grid instead of a second "Per-year detail" section; leave the `run_full_corpus.sh` path unchanged.



- [x] 2026-12-02: **MILM first constructed iteration — mechanism check PASS.**
  `MilmFixture` (two held-out program versions from MILM_DESIGN.md §"First constructed iteration"),
  `MilmRanker` (BigDecimal contribution ranking, stable sort, no language prior),
  `MilmDrillDown` (logical slice selection, exact BigDecimal tie-back, Left on unknown metricId).
  12 tests in `MilmFixtureSpec`. Mechanism verified: ranked metricId switches between OBJ_OVERTIME
  and OBJ_RETIRE when contributions are swapped; detail slice ties back exactly to parent amount.
  310 tests pass (298 prior + 12 new). Commits below.
  Next: (a) run eVA crosswalk v2 after new corpus run completes; (b) design follow-on MILM case
  varying a reconciliation residual (redirects the inquiry per MILM_DESIGN.md §"Why this design").

This is the single list of open work. `SESSION_HANDOFF.md` is a dated log and is long; do not leave to-dos only there. When an item is done, tick it and add the date and a pointer to the evidence. Owner decisions are marked **Owner**. Each section heading names its track (see [`STATUS.md`](STATUS.md)); the track page says what comes first.

Current organization, 2026-11-15: [Track D](tracks/D-experiment/STATUS.md) is the primary experiment; CCP/AIM are its workstreams (formerly B1/B2). Track A contributes intended conclusion material; Berka/C is a footnote candidate. Older task dates preserve their scope and do not imply a current launch instruction.

Seeded 2026-11-11 from the handoff entries. On the same day the handoff was trimmed and its older entries moved unchanged to `docs/archive/SESSION_HANDOFF_ARCHIVE_2026-11.md`; the open items found in them are in the last two sections.

## Immediate follow-up after the current monthly corpus pass (Track D)

### Reporting restart checklist

1. Preserve the stopped attempt, committed journals and ledgers, frozen
   launch identities, checksums, and source controls. Identify the exact
   artifact set that reporting will consume.
2. Publish a native IPID delivery contract at preparation and posting
   commit. Retain the SJE partitions, posted ledger partitions and
   applicable prior-state inputs together with the producer commit, parent
   paths, key bounds, rows, bytes, and write digest. Feed corresponding
   vendor, contract, remitter and assignment partitions to the same extract.
   Generate the remitter reference dimension in opaque IPID order and publish
   it in the same IPID partition set as the journals and ledgers. Preserve
   source ordinal order in the separate TTL remitter delivery streams.
   Validate and catalog both order contracts before committing the snapshot.
   Use an existing committed set for the stopped run or obtain approval
   for a single sequential recovery over its yearly files.
3. Run one extract per committed IPID partition through the shared lane
   budget. Publish detailed view files as a set and stream sorted compact
   partials into reduction. Keep independent sort work concurrent and
   surface partition status, lane occupancy, failure and skew.
4. Review the frozen reporting continuation, including metrics readers,
   storage admission and power handoff. Record owner approval for any new
   pass or loss of parallelism. Reuse the retained corpus financial controls
   for this reporting-only restart. Finish the upstream pass removals before
   the next corpus run, including posting observers, source reconciliation,
   and duplicate verification.
5. Run the old and new paths on the same bounded fixture. Compare SJE
   pairing, annual control totals, IL and GL, permutation statistics,
   exact IPID coverage, retained hashes, and detailed and reduced reports.
   Exercise corrupt bytes, a misplaced IPID, missing and overlapping
   inputs, more partitions than lanes, a skewed partition and a failed
   worker. Check the dashboard rows and inspect actual opens, bytes,
   sort spill, producer commits and concurrent worker intervals.
6. Restart reporting from the verified committed IPID inputs in a new
   attempt directory. Keep the original run and failed attempt as evidence.
   Verify published artifacts, all control receipts, and actual lane use.
7. Before the annual run, separately verify annual expanded posting,
   observed pass shape and parity on the fixture, and bind the annual
   launch to the same synthetic input snapshot. The monthly fixture
   provides no evidence for expanded annual support.
   The two-year monthly and annual fixture now verifies the inline controls.
   The retained annual path consumes the recovered IPID journals through
   `scripts/run_annual_from_partitions.sh`, with expected checksums from the
   recovery catalog and checksum verification during posting.
8. Restore and verify the left-wall request route before pricing it at scale.
   Use the verified monthly outputs as the reference at each cutoff. Produce
   the entire required report set together in one reporting pass per cutoff.
   Use fiscal years as arrival steps for the preliminary trial. Replay
   FY2031–FY2032 and then FY2031–FY2033. Phase 3 owns late arrivals and
   retroactive corrections. Derive the matching monthly IL report from
   committed IPID partitions through the same cutoff. Validate time-keyed
   movement and balance controls from eligible monthly rows. Recompute
   horizon-sensitive totals and features at the cutoff. Verify all 21
   required reports, physical passes, lane overlap and scratch capacity.
   Use the verified replay route for right-wall capability fallback.

### Reflection and independent AI-agent test

- [x] **Write the Codex reflection.** Record the repeat regressions,
  decisions and evidence from this session. Distinguish direct observations
  from repository history and the owner's account of earlier work.
  [Reflection](tracks/D-experiment/CODEX_REFLECTIONS.md#2026-12-06-030817-azt-utc0700--correct-outputs-hid-the-execution-regressions)
- [x] **Draft collaborator correspondence.** Pin the Thursday morning commit
  and give an independent coding agent the functional changes, reproduction
  requirements, and submission instructions. The draft is ready for owner review.
  [Correspondence](docs/COLLABORATOR_CORRESPONDENCE.md#thread-independent-workflow-implementation-exercise)
- [x] **Separate the reviewer scorecard.** Freeze the scoring instructions
  in a local, disconnected evaluator bundle. Share it only after the
  implementation submission is frozen.
- [ ] **Prepare the evaluator-only fixture and pass oracle.** Use more IPID
  partitions than lanes, enough skew to exercise lane reassignment, and
  known control failures. Hold back the data, fault locations, and expected
  trace until submissions are frozen.
- [ ] **Run the independent AI-agent exercise and record the results.**
  Give each participant the same baseline and functional brief. Freeze
  each submission, run the hidden fixture, and record control parity,
  actual detail reads, sorts, spill bytes, barriers, and worker overlap
  by stage. Publish the results and classify any failures against the
  launch and parallelism rules.

- [ ] **Remove the mandatory post-posting reconciliation reread and sort before
  the next corpus launch.** Verify source-to-SJE pairing, lineage, dates, rules,
  delivery cardinality and amounts while each source and its legs are available.
  Accumulate signed nominal totals during the existing ordered SJE read and
  compare with the generation envelope from bounded summaries. Preserve failure
  behavior and bind per-partition receipts to the committed inputs and outputs.
  Carry forward exact coverage and detect duplicate, missing, or altered records.
  The new-snapshot monthly and annual launcher fixtures pass this path.
  Production verification is pending. The default expanded launcher now
  blocks the standalone path for retained inputs without inline receipts.
- [ ] **Remove duplicate admission work.** The combined launcher and the
  corpus launcher both run the same 882-file verifier. The latter rehashes
  manifest and assignment files after checking the digest receipt. Keep one
  authoritative admission check and reuse its bound receipt at the handoff.
  Move the standalone contract ordering/group-size scan into an existing Scala
  write or verification pass. Keep the combined coordinator awake across stages.
  Share the cutoff evidence read and uniqueness work. Schedule source
  assessment and cutoff exports for their actual consumers, outside
  corpus admission. Verify the four-run sequence uses receipt and capacity
  checks at handoff, with no repeated payload admission on immutable inputs.
- [ ] **Review the repeated SJE reads and lane barriers.** Steps 3, 20 and 21
  each read the same yearly journal. Cross-year 5v reads the prepared journals
  again. The launcher also contains `wc -l` journal reads in the step 20 and
  21 metrics paths. Trace whether the active path invokes them and reuse engine
  row counts wherever it does. Trace which consumers can share an ordered stream or bounded partials
  while preserving the work each cost curve explicitly prices. Check whether
  the IL control worker can release the posting lane at ledger commit, and
  whether reporting extraction can begin once its committed ledger dependencies
  are ready while publication still waits for required control receipts.
- [ ] **Assign the posting chain to the four Paper 1 configurations.**
  The owner approved producing GL and permutation artifacts in the posting
  run. Steps 3, 20 and 21 must share the existing ordered SJE read when the
  posting run produces all three outputs. Reject a second journal scan
  for either auxiliary output, regardless of its estimated cost.
  Exclude reads for these auxiliary outputs from the CCP comparison. Preserve
  observed workflow elapsed and I/O as evidence and identify auxiliary costs
  separately. Measure the actual right-wall GL and balance-store workload
  and use step 21 as a capacity diagnostic. The owner accepts spill and a
  sort/reduce of relatively small statistical partials when the result serves
  the experiment. The reduce reads only those partials. Measure partial rows, spill bytes relative to journal input,
  and the effect on posting time. Verify that the current implementation
  actually reduces detail before spill. Record any proposed new physical pass
  for specific owner approval. Verify downstream artifact reuse against the
  matching synthetic snapshot. Repair and verify the four driver contracts
  before comparing the measurements.
- [ ] **Account for checksums and reporting spills.** Preserve independent
  readback verification of stored IL bytes. Verify whether the first reporting
  read can perform it while retaining standalone controls for runs without
  reporting. Distinguish the 5r aggregate spill sort from a journal-detail sort,
  measure its rows and bytes, and verify that expanded reporting merges the
  committed IPID-ordered input without a detail re-sort.
  Reporting now produces period-control rows and verifies ledger bytes in
  its ordered read. Fixture output matches the standalone period view.
  Keep standalone controls for a corpus launch that omits reporting.
- [ ] **Restore parallel general reporting after the current run.** The
  removal of the reporting range process in `c41779d` also removed extract
  worker fan-out. The expanded launcher retained the serial extract/reduce.
  Verify whether existing committed IPID partition boundaries can feed
  independent workers, with complete IPID groups, a shared admission budget,
  skew measurements, and a bounded final reduction. Preserve all report
  totals and checksum coverage. Surface configured and active workers in
  both dashboards from run receipts. Reproduce the serial result on the
  same input before measuring speedup. Any new physical pass requires
  specific owner approval.
- [ ] **Apply the IPID view delivery contract to reporting.** Use one
  independently admitted extract per committed IPID partition and dispatch
  across the configured lanes. Publish
  detailed outputs as a partition set. Feed compact reduction partials into
  a sort that streams to reduce. Preserve parallelism through downstream
  stages and record owner approval for any required collapse.
- [ ] **Audit launch variants and prove the new topology.** The non-generation
  branch of `run_phase2_corpus.sh` still invokes the standalone financial check
  and `ReportingSort`. Keep maintained launch paths on the same verified
  architecture and explicitly identify historical replay paths. Compare existing
  control outcomes and report outputs on the baseline and named expanded
  workload, including an injected mismatch. Record readers, commit points,
  bytes, spills, process memory and overlapping stages. Verify zero mandatory
  reconciliation detail spills on the normal launch path before pricing it.
- [ ] **Make the physical-pass launch gate executable.** Use the pinned command
  path and bounded fixture receipts to check the declared pass plan before scale
  launch. Fail the preflight on an undeclared detail reader, sort/spill, or
  materialization or on any new physical pass without recorded explicit owner
  approval. Include the current reconciliation path as a negative case.

## Explainer and outside communication (Track D / CCP)

- [x] 2026-11-12: **One-page explainer** updated with 2026-11-12 naming standards (P1: Events to P6: Permuted, CCP1/CCP2) and staged to TDS evidence folder (`04-one-page-explainer.html`).
- [ ] **Explainer footer:** add the Sharealedger web address and the repo address. **Owner:** supply both; they are not recorded in the repo.
- [x] 2026-11-12: **Explainer graph:** viewBox / transform scale checked (0.9474 scaling fits canvas cleanly).
- [ ] **Explainer numbers:** review the assumed unit rates and query volumes behind the bowl before the page is shown as more than an illustration (`docs/COST_GRAPH_DESIGN.md`, "Mix graph: model run").

## Cost graphs (Track D / CCP)

- [ ] **2026-12-04 (owner): GERS-005 is also the reporting partition. Stop using `ranges`; do not start another full run on the old path.**
  The ARE partition is permanent; extract worker *k* reads partition *k*; no `ReportingRanges`, no `vendor_ranges.csv`,
  no per-year reporting sort of SJE files; sort only extracted summaries, reduce is the sort exit. Open before code:
  (a) partition function (hash vs range table; `toLong % N` below is invalid, IDs have letter prefixes);
  (b) zero-vendor skew: 67% of FY05 rows are `0000000000`. Two causes measured 2026-12-04: the run never loaded
  the VendorMaster (relative path, 0 entries; make the path absolute and fail the run when an explicit master is
  missing), and ~66% of events in Apr 2005 stay unresolved with the master loaded (payroll/internal descriptions
  and trade names not in the master; typed fallback covers only object classes 11/13/14/15). Fix in synthetic
  generation / own IDs per function;
  (c) DECIDED 2026-12-04: no reporting sort of posted files. `reportingKey` = posting key (checked on full FY05 SJE),
  so extract reads posting output directly; cross-vendor reports sort the per-partition extracts, reduce is the exit.
  Needs an `AGENTIC_ARCHITECTURE_GATES.md` entry first.
  Details: GERS-005 "Revision 2026-12-04" in the gap register.
  **Plan (2026-12-04 10:50 AZT, not implemented):** [`docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md`](docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md)
  — opaque IDs in TTL with a retained crosswalk and origin fields on vendor/contract records, `spp` payroll,
  per-agency unattributed, contracts keyed vendor × voucher, equal-width partition over opaque IDs, no-sort reporting.
  Also found: `typedFallbackInstId` classifies on the surrogate object key, not the true 2-digit class.
  **Principles recorded 2026-12-04** in `docs/VA_DATA_MODEL_CONTRACT.md` ("Corpus reporting principles"): (1) reports tie
  to VA data via an explicit `unattributed`/`other` category; (2) one common aggregated-offset function, offsets marked with
  how generated. Plan step S4a adds the function. **Phase 3:** origin markers become source/process/bookcode fields tied to
  allocations and step-ups — captured in `docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md` ("Phase 3 needs identified…").
- [ ] **GERS-005: ARE IPID-partitioned output for parallel posting — implement before next CCP1 measured run.**
  Design recorded in [`docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md`](docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md) (GERS-005).
  Three changes required (all Scala/Bash, no financial logic changes):
  1. `standardizeAndSort.scala`: accept `--partitions N`; route output rows by `IPID.toLong % N`
     at sort time → `SortedJEFY{yr}_p{k}_{YYYY}_{MM}_exp.csv` per partition, same sort contract.
  2. `LedgerApp` step `2m`: skip entirely when monthly + partitioned (month files non-overlapping);
     run per-partition for annual.
  3. `run_full_corpus.sh` chain worker: dispatch N posting workers after `prep.ok`; concat
     `LDGR{yr}_p{k}.csv` files in partition order to `LDGR{yr}.csv`.
  At `partitions=4` on a 4-slot Mac: posting wall time ≈ longest single partition
  (~18 min) vs. current ~74 min per year at `chainWidth=4`. See GERS-005 for full contract.

- [x] 2026-12-02: **LRU eviction for `Spills` and `ReportingSums` — scales correctly as DAG views multiply.**
  Replaced `mutable.HashMap` in `ReportingSupport.Spills` and `ReportingSums` with
  `java.util.LinkedHashMap(capacity+1, 0.75f, accessOrder=true)`. On new-key count-capacity hit,
  `evictOne()` writes only the eldest entry as a single-row partial instead of flushing the entire
  50,000-entry buffer. Hot keys stay resident; cold keys evict immediately. 290 tests passed.
  Commit `51de709`. Measure on next full-corpus run: compare `spill_chunks`/`partial_rows` vs.
  prior (55 chunks / 2.75M rows worker 1).

- [x] 2026-12-02: **Sparse row-position index (GenevaERS precomputed BST) for `ReportingRanges.boundary()`.**
  `ReportingRowIndex` (new, `corpus` package): `write()` scans sorted movement file once (1 MiB
  buffered), samples every 1000th row `(vendorID, byteOffset)`, rearranges into Eytzinger (BFS)
  flat array (1-indexed, `tree[1]=root`), writes `.rowindex` sidecar. `load()` reads sidecar back
  as Eytzinger tree. `search()` finds largest byteOffset where vendorID ≤ target in ~15 array
  reads (zero divisions). `ReportingSort.sortFile`: calls `ReportingRowIndex.write(target)` after
  `movement` file is complete. `ReportingRanges.boundary()`: loads `.rowindex` once per file, calls
  `ReportingRowIndex.search()` to advance `lo` before the binary search loop — reduces 25 disk
  seeks/cut-point to ~1 disk seek. Ranges phase projected: ~2 seconds vs. 18 minutes.
  8 new tests (`ReportingRowIndexSpec`). 298 tests pass. Commit `c05121c`.

- [x] 2026-12-02: **Adaptive Scala external sort — CLOSED; byte-cap guard added instead.**
  The full shared-budget / in-memory-path / size-estimation design was reviewed and
  will not be implemented: the three optimizations already delivered (streaming sort
  overlap, LRU eviction, rowindex BST) address the real bottlenecks; the architecture
  gate required before this change would need a full-corpus baseline that doesn't exist
  yet; and chunk tuning was already investigated and found not to be the bottleneck
  (2 merge levels at chunk=100K and chunk=200K both). What was missing and is now
  added: a **64 MiB byte-cap guard in `ReportingSort.sortFile`** matching the identical
  pattern already in `SharedJournalSort` and `CorpusExternalSort`. Prevents unbounded
  buffer growth if rows are unexpectedly wide; never fires under current inputs.
  298 tests pass. Commit: see below.

- [x] 2026-11-29: **Owner: three-axis channel framing and five-configuration design.**
  Service horizon is the missing axis; the surface is a rising channel whose floor
  migrates with the request:update ratio. Five configurations replace four: the
  report catalog is an interior point and the true right wall is GL + anticipatory
  stores with measured capability failure. Back-dated-correction drift is Phase 3.
  [Design record](tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md).
- [x] 2026-11-29: **Read-only horizon measurement:** five configurations,
  build day plus request epochs 0/30/60, enforced retention, per-stage receipts.
  All 15 request batches exactly equivalent; measured annual and GL-wall
  failures; trajectories and crossovers recorded.
  [Outcome](docs/VERIFICATION_AUDIT_REGISTER.md). Development evidence only.
- [ ] **Append-only update round:** define the forward-arriving update workload
  (one new source period), measure refresh slopes for the catalog and GL wall,
  and re-plot the five trajectories before any right-side conclusion.
- [ ] **Windows full-corpus new baseline (owner, 2026-11-29):** supersedes the
  2026-11-28 Intel-parity comparison; establish a fresh baseline on the current
  engine. Gates before launch: corpus hash verification (running), disk/power
  checks, explicit owner go. Intel Mac reruns later for publication numbers.
- [x] 2026-11-29: **Bounded annual common-answer recovery proof:** Annual
  movement history fails exact monthly equivalence; fresh Scala source replay
  matches all 21 monthly reference views and 224-source/448-SJE financial controls.
  Baseline FY03 passes. [Evidence and limits](docs/VERIFICATION_AUDIT_REGISTER.md).
  One batch does not close lifecycle cadence, caching, update or pricing gates.
- [x] 2026-11-29: **Owner: initial wall/catalog and aggregate-graph budget decision:**
  Both [development contracts](tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md)
  explicitly approved; not Q2-final or a full-corpus release.
- [x] 2026-11-29: **Four-state functional rehearsal:** Cold build/request routes
  use actual source-only/annual/monthly/precomputed caches, verify allowed query
  paths and deliver all 21 exact reference outputs plus source/SJE controls.
  [Evidence](docs/VERIFICATION_AUDIT_REGISTER.md). Lifecycle cadence, updates,
  warm-cache policy, copy overhead, identities and publication replication remain open.
- [x] 2026-11-29: **Owner: establish working Q2 and open Phase 2 development.**
  Initial questions, evidence/comparison boundaries and iterative final-freeze/
  independent-Control sequence are approved. [Working contract](tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md).
- [x] 2026-11-29: **Initial Phase 2 bounded preflight:** 55 Scala tests,
  admission/11 joint-gate Bash cases, unchanged FY03 smoke and real two-year
  monthly/annual financial/report validations pass. Four serial/two-worker
  functional runs are not the four lifecycle cost points.
  [Commands and evidence](docs/VERIFICATION_AUDIT_REGISTER.md).
- [ ] **Publication measurement sequence (owner, 2026-11-29):** Configure and
  prove the tests on the larger Windows machine, then repeat frozen experiments
  on the Intel Mac with complete measurement, equivalence and replication gates.
  Keep Windows development observations separate from publication measurements.
- [ ] **Q2/Paper 1 progression (owner, 2026-11-29):** Freeze lifecycle requirements
  stages and explicit separate left-wall, IL and right-wall CKB configurations;
  measure equivalent answers including annual replay. Define engine/configuration
  series separately, with the control observed rather than directed. Preserve
  source retention, dependency work, shared-pass costs and rejection criteria.
  [Reasoning and readiness gates](tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md).
- [x] 2026-11-29: **Pre-Phase 2 execution configuration (bounded verification):** Implement shared machine-sized
  admission and arbitrary reporting partition counts; stream final control-sort
  merges into financial checks and run checks concurrently with reporting behind
  a joint acceptance gate. Preserve lineage, complete-key partitioning, bounded
  state, conservation, spill/error handling and separate resource receipts.
  Final 49-test Scala regression, admission/11 joint-gate shell checks and six
  frozen-runtime monthly/annual serial/2/4-worker joint fixtures pass. All 21
  report views plus input manifests match. [Evidence](data/test_evidence/flow_readiness_20261129/).
  This does not admit a full run or establish lifecycle/scale equivalence.
- [ ] **Pre-Phase 2 inputs and measurement:** Design explicitly synthetic
  taxpayer-level receipts with retained agency/unresolved cases; complete
  orchestration/instrumentation measurement and architecture/control tests;
  freeze identities before replicated comparable full runs. Do not treat the
  completed Windows pair as a lifecycle-cost comparison.
  The [taxpayer input/adapter contract](docs/PHASE_TWO_GENERATOR_CONTRACT_V1.md)
  is now design-only documentation; implementation, distribution decisions,
  instrumentation calibration and lifecycle requirements remain open.

- [ ] **Combined-source archive labels:** `corpus_totals.csv` calls all step-ttl rows/bytes expenditure, even for `ttlType B` (first new archive `run_20261113_155156`). Correct the post-engine summary labels after the frozen queue ends; distinguish combined TTL totals from independently reconciled source-family counts. Do not quote the legacy label as expenditure-only evidence.

- [x] **Automatic dashboard startup:** integrated 2026-11-14 as `fe591a9`, after all frozen runs ended. Opens the actual run's macOS dashboard, with `--noDashboard` for headless launches. Bash syntax/diff checks and actual external-window execution passed.
- [x] **Automatic post-gated expanded reporting:** integrated 2026-11-14 as `386e933`; queue option `--reportAfterQueue`, or attach `run_reporting_after_queue.sh --wait` to an existing queue. Incomplete/failed/completed gate checks passed; actual attempt waited for all three validations and used pinned posting generations. No new overlap enabled.
- [ ] **Expanded reporting corpus validation:** focused bounded recovery fixtures later passed; the actual 2026-11-14 attempt failed at the 250,000-row vendor guard for unattributed `0000000000`; no 5r or complete output. Evidence `data/test_evidence/reporting_corpus_20261114/`. Design/test bounded large-group handling before retry; do not just raise the guard. Preserve immutable successful corpus outputs and failed-attempt diagnostics.

- [ ] **Owner clarification, 2026-11-13:** Produce matched AIM3 movement and balance feature inputs in Scala at the SJE and final-reporting boundaries respectively; fix fiscal periods, expose unmatched vendors, and compare three models on identical rows. This is the selected next AI use, not the assistant's financial-pressure suggestion. Add immutable-input reuse for reporting-only queue stages.

- [ ] **Next corpus workload admission:** the expanded Intel runs and cleanup completed; verify source/master coverage, downstream name linkage and current capacity for the next explicitly selected workload. Revenue adapter and connected synthetic smoke are fixed/verified; see [handoff](docs/archive/retired_plans_2026-11-15/CKB_REVENUE_RERUN_2026-11-13.md).
- [ ] **New cost-profile design:** define genuinely different retained outputs and expanded `5v` financial/AIM views over the same canonical SJEs. Measure incremental work/output, not an assumed zero cost. Freeze the resulting foundation before Phase 2 questions.

- [x] 2026-11-12: **Refresh `docs/CURRENT_RESULTS.md`** with completed Run 4 evidence, baseline tag, standardized naming, and "measured, shows, does not show" table per cost point.
- [x] 2026-11-12: **TDS Paper Revision 2 Evidence Folder** created at `docs/tds-evidence/paper-1-rev2-ledger-lab/` (README index, `01-measured-results-summary.md`, `02-mix-cost-curve-model.md`, `03-ckb-cost-model.xlsx` 4-sheet model workbook, `04-one-page-explainer.html`, `05-limits-and-phase2-roadmap.md`).
- [ ] **Draw the Process, Mix and Engine one-page sheets** from the archived CSVs. No script without owner approval (`AGENTS.md`); `awk` numbers plus static pages first.

- [ ] Engine and Process graphs have no model run. Engine needs the Track D corpus run; Process needs CCP4 and CCP5 on the corpus (`docs/EXPERIMENT_STATE_2026-11-11.md`, section 2).
- [ ] Replicate each cost point three times before any cost is quoted. **Owner:** which layout is the reference.
- [ ] Measure an annual-granularity (Run A) corpus run, or keep it labelled as an assumption.
- [ ] **Owner:** P6 basis. The docs say $22.4M; `03-ckb-cost-model.xlsx` computes $22,107,000 from a hardcoded 80,000,000 GB, and its note G7 still says $22.4M. Decide the GB figure and its source, then correct the workbook, `02-mix-cost-curve-model.md` and the explainer label (2026-11-12 handoff, item 1).
- [ ] **Owner:** raw storage in the bowl. P2–P5 charge the full 56.69 GB raw SJE store (P3: $16.12 of $16.29). Decide whether raw storage stays in the cost points, and document the choice in `02-mix-cost-curve-model.md` (2026-11-12 handoff, item 2).
- [ ] Pull each unit rate into `docs/tds-evidence/paper-1-rev2-ledger-lab/RATE_SOURCES.md` from a dated source (price page, date retrieved, unit). Until then the rates are assumptions. Needs web access.
- [ ] Add a conservative-case column to `Model_Parameters` in `03-ckb-cost-model.xlsx` (scan $0.005/GB, reconciliation $0) so both cases are in the workbook, not only the text.
- [ ] Create a named test for full-corpus determinism (byte-identity of the two Monthly executions, per `gold/MANIFEST.csv`). Today only fixture-level determinism tests are named (2026-11-12 handoff, item 3).


## AI and financial exploration (Track D / AIM)

- [x] 2026-12-03: **Zenodo record 24709912 published — eVA 2016–2027 + VA reference tables.**
  18 files, 11.41 GB. DOI: **`10.5281/zenodo.24709912`**. URL: https://zenodo.org/records/24709912.
  Related to: `10.5281/zenodo.23846362` (parent collection, `isPartOf`).
  Script: `scripts/upload_eva_reference_zenodo.py`. Progress: `zenodo_eva_ref_progress.json`.
- [x] 2026-12-03: **Download script updated for Zenodo record 24709912.**
  `scripts/download_corpus_zenodo.sh` now supports `--types eva_new` — fetches 18 files
  from record 24709912 directly into the repo's `data/` tree, verifying MD5 from the
  Zenodo API. `aRef*.txt` → `data/`; eVA CSVs → `data/external/eva/`. Resumable and
  idempotent. Does not require `--data-root`.
  Usage: `bash scripts/download_corpus_zenodo.sh --types eva_new`


- [x] 2026-11-29: **Report-derived evidence graph:** Scala `ReportEvidenceGraph`
  turns an accepted engine relationships report into a bounded multi-parent
  evidence graph (verbatim leaves, exact reconciled roll-ups); real FY2031/32
  derivation and navigation pass on the frozen runtime.
  [Usage](tracks/D-experiment/aim/Q2_PROCESS.md); [audit](docs/VERIFICATION_AUDIT_REGISTER.md).
- [x] 2026-11-30: **QILM Phase 2 fixture (Scala):** `QilmPhase2Fixture` generates
  5000 vendor populations from Phase 2 `relationships.csv` (FY2031-FY2035 window,
  4 annual change-step children per branch). Task: predict which event type
  (COMMITMENT/EXPENSE_PAYMENT/combined/none) shows the most distinctive
  final-step deviation from vendor's own history. Answer distribution: vendor
  48.5%, agency 41.9%, none 7.6%, period 2.0%. 191 Scala tests pass.
  Launcher: `scripts/run_qilm_phase2_pilot.sh`. Fixture:
  `session-run.tmp/phase2_qilm_fixture_v1/`.
- [x] 2026-11-30: **QILM Phase 2 pilot (Python):** set up torch/Python 3.10
  environment, ran `qilm_exploration_pilot.py` against Phase 2 fixture.
  Native 63.78%, prose 54.62%, text_tuple 49.17%. Mechanism thresholds NOT
  met: native<75%, advantage 9.17pp (threshold 10pp). Ablation checks PASS:
  disabled −20.5pp, shuffled −30.5pp. Quantity signal present on real
  Phase 2 populations; thresholds fall short. Single Intel Mac replicate.
  [Evidence](data/test_evidence/qilm_phase2_exploration_20261130/README.md).
- [x] 2026-12-01: **EvaSourcePrep complete — two bugs found and fixed.** (1) 2024 file
  used quoted-header style; `normalizeHeader` now strips quotes. (2) `Line_Total_Change != 0`
  was wrong as an amendment signal (non-zero on ~100% of rows); replaced with
  `Order # -V\d+` suffix check (18.4% of rows in real data). Full corpus re-run
  (161s): 26,838 assigned, 1,908 excluded. Distribution: NO_LOSS 67%, SEASONALITY 21%,
  FRICTION 10%, MISLEADS 2%. 213 Scala tests pass. Output: `data/aim_source_prep_v1/`.
  Gate doc updated. Corpus is diverse and ready for AIM engine admission gate.
  See `tracks/D-experiment/aim/STATUS.md` and `SESSION_HANDOFF.md`.
- [x] 2026-12-01: **[GAP CLOSED] Fund/Object/Program/Source reference tables populated.** Real VA tables found in `ckb_synthetic_20261115` workspace (not Zenodo — the upload was 0/18, the files were already local). Copied into `data/`: Agency 324 rows, Fund 876 rows, Object 471 rows, Program 1,648 rows, Source 2,258 rows. Every previous run had unresolved dimension codes; next full corpus reporting rerun will carry real dimension names. See `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md`.
- [x] 2026-12-01: **[GAP 2 ADDRESSED] eVA→VA vendor ID crosswalk implemented.**
  `EvaCrosswalk.scala` (Scala engine, corpus package) normalizes vendor names and joins
  eVA entity IDs to VA vendor IDs by exact normalized name. Strategy: uppercase, strip
  legal suffixes (INC/LLC/CORP/LTD/CO/CORPORATION/INCORPORATED/LP/LLP), strip punctuation,
  collapse whitespace. Output: `data/eva_crosswalk_v1/eva_crosswalk.csv`.
  25 new tests pass (249 total). Gate: `data/eva_crosswalk_v1/CROSSWALK_COMPLETE`.
  Script: `scripts/run_eva_crosswalk.sh`. Test run with development-fixture VendorMaster
  (1,248 entries): 1,462 matched / 128,170 total. Full match rate requires the
  pipeline-generated VendorMaster (98,865 vendors) — re-run after the next full corpus pass.
  See `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md`.
- [ ] **Re-run eVA crosswalk with full pipeline VendorMaster:** After the next full
  corpus reporting run produces the pipeline-generated VendorMaster (98,865 vendors),
  re-run `bash scripts/run_eva_crosswalk.sh --evaDir <eVA_opendata> --master <pipeline_master> --out data/eva_crosswalk_v2`
  to get production match rates. The 26,838 archetypes in `eva_source_truth.csv` can then
  join to the full Virginia corpus for the three-model experiment enrichment.

- [x] 2026-12-01: **AIM-v1 engine admission run COMPLETE.** All 14 financial years
  (FY31–FY44) and archetype-retention gate passed rc=0. Build `aim-v1-e4faf2c`,
  229 s total wall. `AimRetentionCheck` CKB: 375,634 vendors checked, 0 failures.
  `VALIDATION_COMPLETE` at `session-run.tmp/aim_v1_run_20261201/`. PO-only corpus
  (~751K SJEs); synthetic is an enhancement on Phase 2 foundation, not a replacement.
  Owner decision required: how eVA archetype signals connect to Phase 2 financial
  outputs for AI training. See `tracks/D-experiment/aim/AIM_V1_ADMISSION_GATE.md`.
- [x] 2026-12-01: **AIM archetype connection design completed.** eVA archetypes connect to the full Virginia corpus via `EvaCrosswalk` (eVA entity code → VA vendor ID by normalized name). After full corpus rerun, archetypes become an evaluation lens on the three-model experiment: SEASONALITY/FRICTION/NO_LOSS vendors test whether Model 3 (pre-posting SJE) recovers more signal than Model 1 (posted GL). No synthetic insertion needed; the crosswalk is the connection.
- [x] 2026-12-01: **Synthetic source populations gate declared (owner decision: do before vendor work).** Three populations approved: (A) synthetic employees decomposing real payroll batch totals, (B) synthetic tax remitters decomposing real revenue aggregates, (C) synthetic deed transactors. All anchored to real posted control totals. Same archetype signals as eVA work (SEASONALITY/FRICTION/NO_LOSS/MISLEADS). Gate: `tracks/D-experiment/aim/SYNTHETIC_SOURCE_POPULATIONS_GATE.md`.
- [x] 2026-12-01: **Typed instrument schema gate declared.** TTL fallback to change `UNKNOWN_INST` → typed instrument IDs for PERSONAL SERVICES / COST_ALLOC / INT_TRANSFER / revenue-source rows. 185M-row zero-vendor group splits into bounded typed groups. Gate: `tracks/D-experiment/aim/TYPED_INSTRUMENT_SCHEMA_GATE.md`.
- [x] 2026-12-01: **Revenue TTL workload gate declared.** 17.75M APA revenue rows through the existing TTL path; `REV*` accounts in GL and LDGR; real net income computable. Gate: `tracks/D-experiment/aim/REVENUE_TTL_GATE.md`.
- [ ] **IMPLEMENT: Typed instrument schema change** — `standardizeAndSort.scala` `buildExpensePairs` / `buildRevenuePairs`: add `typedFallbackInstId` helper so PERSONAL SERVICES, COST_ALLOC, INT_TRANSFER, and revenue-source rows get deterministic instrument IDs from `StablePartyIdentity.opaque` instead of `0000000000`. Gate: `TYPED_INSTRUMENT_SCHEMA_GATE.md`. Must be done before synthetic populations and before full corpus run.
- [ ] **IMPLEMENT: `SyntheticPayrollPrep.scala`** — decomposes real payroll batch totals (streamed APA expenditure rows where VENDOR_NAME = "Payroll" etc.) into synthetic employee source records in APA expenditure format. Control: sum per AGENCY × OBJECT_2DIGIT × MONTH = real batch total. Embeds SEASONALITY/FRICTION/NO_LOSS/MISLEADS archetype signals. Gate: `SYNTHETIC_SOURCE_POPULATIONS_GATE.md`.
- [ ] **IMPLEMENT: `SyntheticRevenuePrep.scala`** — decomposes real revenue aggregates (TAXES source type: EMPLOYER WITHHOLDING, ESTIMATED INCOME TAX, MOTOR VEHICLE RENTAL TAX, DEEDS OF CONVEYANCE) into synthetic payer source records in APA revenue format. Control: sum per SOURCE × MONTH = real aggregate. Gate: `SYNTHETIC_SOURCE_POPULATIONS_GATE.md`.
- [ ] **IMPLEMENT: APA quote-aware CSV parser fix** — `standardizeAndSort.apaTTL`: 23M rows with misidentified VENDOR_NAME due to comma-in-quoted-field. Fix the APA CSV parser to handle RFC-4180 properly. Preserve existing measured baseline. Gate: existing `docs/IDENTITY_AUDIT_FINDINGS_2026-11-14.md`.
- [ ] **QILM Phase 2 follow-on — DEFERRED (owner direction, 2026-12-01):** Decision deferred until after the full corpus reporting rerun with `VendorMaster_full.csv`. The resulting report data will inform whether the QILM re-balanced fixture investigation is worth the investment. Current evidence preserved at `data/test_evidence/qilm_phase2_exploration_20261130/`.
- [x] 2026-11-29: **First bounded linked-aggregate representation/interaction:**
  Scala fixture/reader validates 47 nodes/78 links, shared intersections, exact
  signed/zero/unavailable values and matched three-way evidence below 32 KiB.
  Ten tests and real command-file navigation/export pass; extreme decimal
  expansion is rejected before materialization. [Usage](tracks/D-experiment/aim/Q2_PROCESS.md).
  This is development evidence, not a trained DAG-aware model.
- [ ] **AI-substrate corpus slice (owner decision required):** The Phase 2
  financial corpus has 2 agencies/funds/commodities — no dimensional variety.
  The QILM exploration task requires structural relationship navigation, which
  needs varied per-vendor dimensional assignments, event-lifecycle links,
  connected components, disconnected sources, and abstention-worthy overlaps.
  Build a separate small Scala generation slice (50–200 vendors, 3–5 years)
  that produces `ai_substrate_relationships.csv` + `ai_substrate_truth.csv`.
  Does NOT go through the financial engine. Owner must confirm dimensional
  design and truth-file labels before Scala is written.
  See `SESSION_HANDOFF.md` (top entry) for the full design table.
- [x] 2026-11-30: **Continuation conversations v1 (8 development examples):**
  Phase 1 pilot conversations authored against Phase 2 report output for
  four vendor profiles (stable, volatile, single-year spike, measure-contrast).
  Format review surfaced four additions needed for Phase 2: abstention types
  (scope/grain/unknowable), partial sub-types, continuation-suggestion field,
  response-type label. v2 format defined in README. Ready for Phase 2
  industrialisation (50–600+ conversations).
  [Evidence](data/q2-development/continuation_conversations_v1/README.md).
- [x] 2026-12-01: **Continuation conversations Phase 2 — CLOSED (owner direction).** The proposed format generated yahoo-style question-answer pairs that are not the right training data design for this project. The 8 development conversations in `data/q2-development/continuation_conversations_v1/` are retained as historical evidence; no Phase 2 industrialisation. The AI training substrate question is re-opened under the three-model experiment design.
- [ ] **Phase 2 aggregate-DAG exploration (owner, 2026-11-29):** Declare a bounded
  working graph/frontier and memory budget; preserve node scope, typed measures,
  availability and explicit non-additive links in all three matched encodings.
  Test useful unseen paths/combinations, quantity/graph ablations and unsupported
  requests/abstention before freezing fresh grouped evaluation cases. The existing
  fixed-branch selector is not this model. [Initial scope](tracks/D-experiment/aim/Q2_PROCESS.md).
- [x] 2026-12-01: **2026-11-18 continuation pilot — CLOSED (owner direction).** Same reason as above: the pilot would generate the same yahoo-like question-answer format. Closed without execution.

- **Native-AI exploration (owner, 2026-11-14; historical Phase 1b wording):** Design reusable conditional exploration of corpus dimensions, measures and learned concepts; define exact versus estimated answers, held-out question combinations and a bounded Intel pilot. Keep prior task-specific tests as limited evidence. See `tracks/D-experiment/CODEX_REFLECTIONS.md`, 2026-11-14 entry. Do not select a runtime/model or claim capacity without investigation.

- [ ] **Track B review prerequisite:** resolve `00YY/MM` payment-period handling in `fit_vendor_survival_balance.py` and `fit_vendor_survival_combined.py` against `three_model_core.py`, then rerun affected comparisons with old evidence preserved. Codex source finding, 2026-11-12 22:37 AZT; score impact unknown. Before LLM training, distinguish a practical model comparison from a language-prior ablation and fix input/inference contracts ([assessment](tracks/D-experiment/PAPER2_ASSESSMENT_2026-11-12.md)). No new Python authorized by this note.

- [ ] **Owner:** decide D9, net income (proposed: net expenditure per agency and fiscal year, `EXP*` debits only; `docs/THREE_MODEL_EXPERIMENT_PLAN.md`). Reopened 2026-11-12: raw `apa_revenue` exists (17.75M rows) and the TTL has a revenue path with no real-corpus run, so "no revenue" is a Gold limit, not a corpus limit. Candidates: reserves per fund (cash or encumbrance basis) or the statement tie-out (plan section 8).
- [ ] **Owner:** pick the first anchor figure for the statement tie-out (plan section 8). The ACFR is published for FY2002 to FY2025; FY2012 sections G and L were read. See `docs/VA_AUDITED_AND_PUBLIC_DATA_SURVEY_2026-11-12.md`.
- [ ] **Owner:** state the basis for any reserves or net income target (cash/budget, encumbrance, modified accrual); the same fund differs by basis in the ACFR.
- [ ] **Owner:** say where the raw `VARawFiles` (including the 14 `Budget FY20NN.csv`) are; they were not found on the M1 Mac. Budget has no Gold stage and no workload declared.
- [ ] Draft a one-fund, one-year ACFR-to-corpus mapping (General Fund FY2012) with the difference itemised; read ACFR sections K and O first.
- [ ] Compare USAspending federal awards to Virginia state recipients (FY2012) with the ACFR federal revenue line and the `apa_revenue` Federal source rows.
- [ ] Run APA revenue through the Scala TTL for one year (for example FY2012) so Gold has `REV*` accounts; check GL, LDGR and raw revenue sums agree. Declare workload and CKB placement per `docs/AGENTIC_ARCHITECTURE_GATES.md` first.
- [ ] **Owner:** decide whether the account text stays in the verbalized records, and whether the period text (`0016/01`, `2015/07`) is normalised.
- [ ] Step 5, IL-Native on fixtures, then on Gold.
- [ ] Step 6, choose the model (Apache 2.0; check version and advisories first).
- [ ] Step 7, fine-tune, score, write `data/test_evidence/three_model_experiment_results.csv`.
- [x] Intel run (CSV timestamps 2026-11-12 20:37 to 20:43): AIM1 (all 14 years), AIM3 (hold-out C = 0.7527, p = 0.001, PASS), AIM4 (FAIL, 2/5 Q4-ratio) on the Gold final views. Evidence: `data/test_evidence/AIM1_noninjectivity_all_years.csv`, `data/test_evidence/AIM3_survival_windows.csv`, `data/test_evidence/AIM4_seasonality_results.csv`.
- [x] ARM run (2026-11-12 21:32 to 21:35 local, 2026-11-13 UTC): AIM1, AIM3, AIM4 reproduced with identical results; 44 Gold input files verified against the Gold `MANIFEST.csv`. Evidence: `data/test_evidence/aim_run_arm64_20261113/` (`RUN_ENV.txt`, `RUN_INPUTS.csv`). Audit register: last entry.
- [x] **AIM3 balance baseline, matched split** (ARM run): the Intel baseline (C = 0.7783) had FY2014 in both train and test; with train FY2010-2013 and test FY2014-2015 the balance C = 0.7683 (commitment 0.7527, delta +0.0156), time-trend control 0.4999 (FAIL). Evidence: `data/test_evidence/AIM3_balance_baseline.csv`. No measured gain from the commitment view alone over posted totals on that matched split; combined findings remain provisional pending the period-validity review.
- [ ] Validate the existing provisional AIM3 combined result against balance alone after resolving fiscal periods; preserve old evidence and assess split stability. The comparison has been run; its validity is still open. No new Python authorization follows.
- [x] Requested by TDS Paper 2: AIM3 walk-forward on the final views (mean C = 0.7629, 4 windows; balance mean C = 0.7780 on the same windows). Paper 2 text to be updated from the ARM result; TDS evidence copies refreshed after owner review.
- [x] 2026-11-13: Reconcile the eVA PO counts. `TEST_DESIGN.md` §8 corrected: "133.46M" was the all-family total, not PO alone. PO: 18,407,581 parsed / 18,081,738 accepted (all 17 files, `CORPUS_FINDINGS.md`); pipeline FY2003–FY2016: 15,603,041 PO source rows (audit register). eVA PO file range corrected to FY2001–FY2018 (17 files, no FY2009; FY2001/2003/2004/2005 stubs or partial). FY2002 is not usable (64,743 rows, majority outside FY); the pipeline eligible-year rule (FY2006–2008 + FY2010–2016) applies regardless.

<a id="track-d-control-comparison-track-d"></a>

## Track D: Primary experiment and shared work

- [x] 2026-11-15: Measure zero-ID report practicality and save conditional full-corpus projections; [receipt](data/test_evidence/component_pilot_0304_20261115/zero_key_projection/README.md). Actual representative/stress probes passed; no full-run readiness claim.
- [ ] Before full corpus, profile one current real year after actual parser/reference/source-policy changes: zero movement/balance counts, key diversity, byte widths and output/scratch. Reconcile the zero-only 3.2–3.3 h matched and 10–11 h distinct-heavy scenarios with practical run time; no fake vendor splitting or silent output reduction.

- [x] 2026-11-15: Prepare verified FY2012 General Fund anchors/closing bridge and scale-ladder inputs; two offline checks pass. [Receipt](data/test_evidence/component_pilot_0304_20261115/anchor_preparation_2012/README.md). This is not an observed-corpus tie-out.
- [ ] Implement and admit the prepared FY2012 test per the existing pilot contract: general calendar, anchor-ordered calibration, sorted uniqueness/master emission, bounded 16-reader merge and manifest-driven controls; unchanged lineage-v2 regression before 90/3,000/30,000-event runs. Keep hot-key/full-corpus gates separate.

- [x] 2026-11-15: Close bounded pilot source/document/rule lineage checks with actual FY2003/04 consumers, unchanged ledger/GL and negative controls; [lineage-v2 receipt](data/test_evidence/component_pilot_0304_20261115/README.md#lineage-v2-continuation-after-consolidation-2026-11-15). Full-corpus coverage remains open.
- [ ] Before interpreting new cost curves, specify the role of audit identity fields in permutation/query capability. Lineage enrichment changes permutation capacities despite unchanged financial outputs; preserve both versions and their scope.

- [ ] In the separate paper-writing sessions, add phase introductions before Papers 01/02, before 03/04, and at later phase boundaries. Frame the following papers and summarize prior conclusions with evidence qualifications; see the paper revision plan. Preserve existing paper numbers and private-source workflow.

- [x] 2026-11-15: Repository consolidation after bounded pilot checkpoint `213b20f`: current document map, authoritative plans, superseded pointers and link checks; evidence/reflections preserved and engine changes excluded. [Receipt](docs/archive/consolidation_2026-11-15/README.md).

Current direction is the 2026-11-15 [strategy](docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md)
and [Phase 2 proposal](docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md). Older Phase 1b
sequencing and reclass-in-Phase-2 tasks below are historical backlog; papers are
revised separately and broader allocation/reclass work belongs to Phase 3.

- [ ] Extend the bounded pilot scenario matrix for the next versioned generation slice and confirm monograph paper mapping; see [connected-process strategy](docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md) for Phase 3 ideas and bias controls.

- [ ] **Pre-question foundation (owner, 2026-11-15):** connect/scale synthetic inputs; add date/coverage/hierarchy validation views; complete multidimensional vendor CKB reporting; verify the connected fixture; then run and inspect one new full corpus execution before defining Phase 2 questions. Reclass engine creation/extension is deferred to the Q2 response.
- [x] **Retire prior expanded datasets:** monthly_a/b/c generated outputs deleted per owner, 376.43 GiB additional free space; 1,050 retained evidence files hash-verified. Receipt: `data/test_evidence/corpus_cleanup_20261115/`.


- [x] Generate a reproducible synthetic reclass reference/history pack informed by official VA examples, with publications optional provenance: `data/synthetic/reclass_history_v1/`; 18 tests and byte-identical replay. Real-surrogate crosswalks and financial consumers remain separate work.


- [ ] Resolve 371 ambiguous APA reference names with an explicit key/date contract before the identity-recovery corpus run; preserve candidates in `data/test_evidence/identity_recovery_20261114/conflicts.csv`. Owner-authorized deletion of the three prior expanded execution datasets on 2026-11-15 recorded 452 GiB free; recheck live capacity/scratch before admission; evidence/Gold preserved. See `docs/IDENTITY_RECOVERY_V1_DESIGN.md`.


- [x] **Read-only identity/concentration audit:** completed 2026-11-14; all source/journal/canonical row-count controls match and 26 tests pass. Findings: `docs/IDENTITY_AUDIT_FINDINGS_2026-11-14.md`; compact evidence: `data/test_evidence/identity_audit_20261114/`. No vendors or financial outputs changed.
- [x] 2026-12-01: **VendorMasterBuild complete — 77,153 vendors extracted from 14 years of PO files.**
  `VendorMasterBuild.scala` (Scala engine, step `vmb`) streams all PO files, applies
  VENDORID shape guard (`[A-Za-z]{0,3}\\d+(-[A-Za-z]+)?`) and VENDORNAME letter guard
  (name must contain at least one letter — filters prices/amounts in name column),
  and writes `data/VendorMaster_full.csv`. 77,153 distinct vendor names; 7.5 MB; 2,561
  collisions logged (data quality: corrupt rows where price/amount in name or ID field).
  Gate: `data/VENDORMASTER_COMPLETE`. Script: `--step vmb --inPath <VAPOData> --out <path>`.
  Previously the VendorMaster had 1,248 fixture entries — the vast majority of payment
  transactions landed in `UNKNOWN_INST`. Now every vendor that appeared on any PO is
  resolvable. 262 Scala tests pass (13 new).
- [ ] **Identity/reporting corpus gate:** focused recovery fixes/pilot passed (see identity-recovery evidence); verify corpus-wide application and resolve source CSV/schema semantics (23,021,103 expense-name interpretation differences), canonical literal-key order (214 decreases), and bounded reporting (41 oversized groups), before a new identity-recovery corpus run. Existing tiny fixtures do not establish corpus coverage. Refined 3,794,594 unmapped source-name candidates are not verified legal entities or a generation target. Keep original Gold and measured outputs immutable; do not split parties arbitrarily to evade the row guard.
  **Note 2026-12-01:** `VendorMaster_full.csv` now resolves 77,153 vendor names from PO
  data. The next full corpus run with `--vendormaster data/VendorMaster_full.csv` will
  resolve the previously unmatched payment transactions. Rerun step `ttl`/`2` with this
  file before assessing the remaining unresolved names.

- [ ] **PO quote-aware recovery (2026-11-14):** CKB quarantines ~24,700 PO records that the control recovers via two-pass parsing (RFC-4180 boundary detection + strict `csv.reader` first, literal-tab fallback). Root cause in [`VERIFICATION_AUDIT_REGISTER.md`](docs/VERIFICATION_AUDIT_REGISTER.md) (bottom entry). **Owner decision:** fix `PORecordReader.scala` before or after Phase 2 synthetic data work. Impact on vendor survival / AI features unknown until per-year breakdown is run.

- Historical broad-strand backlog is [preserved](docs/archive/consolidation_2026-11-15/docs/PHASE2_SYNTHETIC_DATA_PLAN.md); select future slices under the current strategy rather than executing the old plan.
- [ ] **Current editing handoff (2026-11-14):** Execute `tracks/D-experiment/MEMBER_REPO_EDITING_PLAN_2026-11-14.md` in the authoritative member repository: revise monograph 00 plus Papers 1/2 for Denna review. Generation and expanded-view repair do not block this package.

- [ ] **Codex:** develop Phase 2 proposals using the owner-requested [temporary working list](tracks/D-experiment/CODEX_PHASE2_WORKING_LIST.md) and [reflection journal](tracks/D-experiment/CODEX_REFLECTIONS.md). Only CKB-side Codex updates these files. They remain in this repository and are not a control-side handoff or finalized question set.

- [ ] **Owner:** add a pointer in the control repository's `SESSION_HANDOFF.md` to this repository, baseline tag `companion-measured-baseline-20261111` (`c3667e4`), and the SHA of the results-evaluation commit once it exists, so Codex can see the assessment of its work. The evaluation commit does not exist yet; branch and wording are the owner's call. Codex's first CKB access has occurred and is logged in the baseline record.
- [ ] When Control changes are relevant, digest commits since the last recorded revision; documentation-only consolidation needs no new Control read. The prior Codex digest covered `3c50c19..ab0f7f0`; the next digest starts at `ab0f7f0`. Update `tracks/D-experiment/STATUS.md` and log the reading in `docs/COMPANION_BASELINE_RECORD_2026-11-12.md`, section 2.
- [ ] **Owner:** revisit and approve [`tracks/D-experiment/COMPARISON_PLAN.md`](tracks/D-experiment/COMPARISON_PLAN.md). Part A comparison remains open; Part B's blind-before-exposure premise no longer holds after Codex's first CKB access and needs redesign before use.
- [ ] Reconcile before any whole-run comparison: revenue, PO quarantine sets, year populations, timed scope (baseline record section 3). Hardware is the same class, both Intel, so it is not a difference. Update the existing comparison plan when reconciliation is complete.
- [ ] When the official attempt is accepted: one-page comparison on reconciled populations. The Engine graph waits for it.
- [x] **Owner:** open this repository to Codex for Phase 2 collaboration. First access occurred 2026-11-12; details are logged in `docs/COMPANION_BASELINE_RECORD_2026-11-12.md`, section 2.
- [ ] **Owner:** accept or change the Phase 2 design in `tracks/D-experiment/STATUS.md` ("Phase 2 design"): Bob extends the control, Codex extends the CKB, questions formed on the CKB side and committed at gates Q2-draft and Q2-final (with the evaluation criteria), then given to the control. Measure (owner, 2026-11-13): total processing of Phase 1 + Phase 2 together on each system, every Phase 1 change noted; Bob proposes cold-total and marginal numbers, a capabilities axis, Phase 1 regression checks and a change log. Decide: accept those refinements, and whether a post-Q2 cold set goes to both builders.
- [ ] **Owner:** record the memory-test status (plant a fact, new session, ask) for Codex, Bob, and the other Codex instance, including how memory can be controlled; log evidence rather than assuming isolation. Codex has already been engaged in this repository; consult Bob again before Q2-draft is finalized (see `tracks/D-experiment/STATUS.md`).
- [ ] Before Bob begins Phase 2 control implementation: fetch `ledger-lab-control` to `origin/main`, run the digest from `3c50c19`, and tag the control's final accepted Phase 1 revision. Isolation (owner, 2026-11-13): no fresh clone and no separate machine; Bob builds in the existing control working copy with the hook and rules installed (uncommitted until agreed); open the control folder alone. Done 2026-11-13: control folder trusted (owner); the corpus and output roots from the control's environment notes added to `.bob/hooks/allowed_roots.txt` (paths are on the Intel host, `/Users/ktwitchell001/workspace/...`; they do not exist on this M1 Mac, so confirm which machine runs Bob's control sessions). Still to do: run the startup probes and the memory smoke test in the live Bob control session (owner, in development, on the Intel host). Done later 2026-11-13: owner agreed the package; control runs on the Intel host; header fixed; `scripts/run_control.sh` launcher added (owner chose it over a read-only mount); Bob's own fetch and digest done and logged (third reading); Bob's concurrence entry written in the control handoff. Committed and merged to the control's `main` as `ab0f7f0` on 2026-11-13 (owner instruction; 54 tests pass; stray branch `origin/baseline-knowledge-sharing` deleted), so the fetch target is now `ab0f7f0`. Python in the control repository is fine (owner).

## Repo and machine housekeeping (all tracks)

- [x] 2026-11-12: `aim-three-model` merged into `main` (`d356143`); the working copy is on `main`. Only `SESSION_HANDOFF.md` conflicted.
- [x] 2026-11-12: root `STATUS.md`, `tracks/*/STATUS.md` and `docs/README.md` created (session 1 of `docs/PROJECT_ORGANIZATION_PLAN.md`).
- [x] 2026-11-12: `main` and the tag `companion-measured-baseline-20261111` pushed (`main` at `ef78576`).
- [x] 2026-11-12: `AGENTS.md` "Before Editing" now says to read `STATUS.md` first.
- [x] 2026-11-12: `aim-three-model` deleted (local and remote; it was merged into `main`). `trackC` and `trackD` stay as history.
- [ ] **Owner:** re-enable Spotlight with `sudo mdutil -i on /` (turned off for timing test 2).
- [x] Hand Track D to Codex: done earlier; the control repository and its Intel host are running (see `tracks/D-experiment/STATUS.md`).
- [x] `SESSION_HANDOFF.md` trimmed from 3,794 to about 135 lines on 2026-11-11; older entries moved unchanged to `docs/archive/SESSION_HANDOFF_ARCHIVE_2026-11.md` (byte-checked: the two files together equal the original).
- [ ] Other documents cite old handoff entries by name (`docs/CORPUS_SCHEMAS.md`, `docs/FULL_CORPUS_RUN_CHECKLIST.md`, `docs/VERIFICATION_AUDIT_REGISTER.md`, Scala comments in `CorpusProfile.scala` and `CKBViews.scala`). The handoff header says these now mean the archive. Update the links if wanted.

## Engine and cost-curve items (Track B1; from the handoff, collected 2026-11-11)

Source entries are in `SESSION_HANDOFF.md` (run 3 and run 4) or in the archive (the others). Check the source before acting; some were written before runs 3 and 4.

- [ ] **Owner:** fuse steps `3`, `20`, `21` into one CKB pass? It changes what the CCP1 cost point measures, so it needs a decision first (archive, "Fusing steps 3, 20, 21").
- [ ] Estimate what the full corpus would need without CKB (cloud sizing and time). A candidate analysis; nothing measured (archive, 2026-11-10 to-do).
- [ ] Consider initializing binary-search paths in the CKB to speed it further. Not discussed; declare the workload and CKB placement per `docs/AGENTIC_ARCHITECTURE_GATES.md` first (archive, 2026-11-10 to-do).
- [ ] Failure path not run: a failing year should stop new years.
- [ ] Designed test of the `FY<yy>` symlink swap while `5v` reads. Runs 3 and 4 committed chains during `5v` with no harm seen, but that was not a designed test.
- [ ] Compare the merged SJE across runs (only the SHA-256 list `gold/MANIFEST_SJE.csv` exists; the files themselves were deleted).
- [ ] A replicate of the run-2 layout on a quiet machine (runs 3 and 4 are replicates of each other, not of the baseline).
- [ ] Optional: stamp "pipeline complete" and "chain end" in the wall-clock CSV so the unmetered post-pipeline tail is recorded every run (about 54% of chain wall in run 3; the `sje_balance` awk is most of it). **Owner:** the awk controls stay in Bash.
- [ ] Windows validation is still pending (archive, "Windows Validation (pending)").

## Model tests (AIM) from the archive (Track D / AIM)

- [ ] **AIM4** (STL decomposition per agency x NIGP class, Q4 test, majority-of-agencies rule) and **AIM5** agency reconciliation (`scripts/fit_agency_name_classifier.py` exists), then AIM2: not run to the locked protocol. Python was approved earlier for these; restate the approval and ask "could Scala do this?" before writing anything (`AGENTS.md`).
- [ ] AIM3 caveat: churn rises from 24% to 33% over FY2012-FY2015, so some of the 0.7527 hold-out signal could be a time trend, not vendor information. The script does not separate the two. The hold-out also uses only four training years and four features.
- [ ] The AIM3 walk-forward uses 4 windows in place of the locked 7. **Owner:** agreed "for now", not independently confirmed (archive, 2026-11-11 PLAN entry).

## Low priority and unchecked (mixed; Track C for Berka)

- [ ] Berka authors' terms of use (Track C is illustrative only, not Paper 2 evidence).
- [ ] Older unresolved items last mentioned in the 2026-11-04 to 2026-11-06 entries, not re-checked since: stale seed ledger gives a ledger sum of 6.00; the PRICE guard quarantines 17 rows, not 4 (empty-price rows); Windows `commit_attempt` copies instead of symlinking. Check whether later work resolved them before spending time.
