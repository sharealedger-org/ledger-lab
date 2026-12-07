# Track D / CCP: Cost and capability measurements

The December 7 repository review archived retired diagnostic logs locally.
The completed CCP runs and snapshot references were retained for AIM and
Phase 2 review.

**Month-end comparison complete.** Three replicates at months 6, 12 and
24 passed all nine four-way month-end checksum comparisons and 45 request
comparisons. See the [timings and interpretation](../../../docs/VERIFICATION_AUDIT_REGISTER.md#bounded-ccp-results-and-interpretation-december-2026).

The owner requested a new four-configuration
run requiring monthly opening, movement and closing outputs. The
[pass plan](../../../docs/CCP_AIM_PILOT_PASS_PLAN.md#month-end-comparison)
records the retained-state and replay paths. A bounded fixture matched
96 monthly close receipts across eight ranges. A modified journal failed
its checksum control before publication. The full run exercised the
same approved snapshot and request set at months 6, 12 and 24 with three
replicates. The audit scores this package separately from the previous
period-movement comparison.

**2026-12-06 — Measured bounded CCP pilot complete.**
Commit `b0508c0` ran the 2,000-component FY2036–FY2037 snapshot through
all four configurations at months 6, 12 and 24. After the first round,
the same snapshot, shared journals, and request set ran at months 3 and
18. Each cutoff has three replicates. The supplemental coordinator reused
the committed preparation catalogs. It carried monthly state on its own
report schedule, so its monthly posting intervals differ from the first
round. Both rounds used eight IPID ranges with at most three concurrent
lanes. The pinned data and engine checks passed before launch.

Both coordinators completed successfully, publishing 60 report receipts,
15 monthly close parity receipts and 75 request parity receipts. Both
retained-product and source-replay deliveries were exercised. The combined
measured sequence ran from 09:13:53 to 11:01:00 MST. Free space finished
at about 75 GiB, above the 40 GiB reserve. No results were retired.
The [tracked timing CSVs](../../../data/test_evidence/ccp_20261206) mirror
the OneDrive Gold snapshot. The local runtime artifacts are under
`session-run.tmp/ccp-aim-bounded-inputs-20261206/`.

**2026-12-06 — Bounded monthly and AIM pilot.**
The 2,000-component, FY2036–FY2037 launch candidate is staged with
69,139 financial source records and PASS on 173 prepared input files.
The 120-component expanded fixture completed eight report builds at two
cutoffs and six request comparisons. Monthly carry-forward matched a fresh
replay across all eight ranges and rejected a corrupt prior close.
The fixture exercised payroll accrual and payment, tax assessment and
settlement, the retained response path, and a fresh PO quantity fallback.
A keyed request pruned seven ranges. Forty-six focused Scala tests passed.
The retention forecast is about 20 GiB before margin and 40 GiB with
margin, within roughly 57 GiB above the existing reserve. Stage three
replicates at months 6, 12 and 24 with four lanes and eight IPID ranges.
Only source generation and validation have run at the launch scale.
Commit and measured launch await the owner's approval.

The [pilot pass plan](../../../docs/CCP_AIM_PILOT_PASS_PLAN.md) describes the
uncommitted producer, posting, reporting and coordinator changes for review.
The 12-component FY2036 fixture emitted 38 monthly segments containing all
362 original journal rows. An intra-year source replay matched the 31
eligible segment receipts exactly. A corrupted journal segment failed
before publication. The frozen coordinator completed all four builds at
two cutoffs and published eight report receipts. Monthly and left-wall
view payloads matched. Annual and right-wall view payloads matched. The
current implementation posts period movements.
That initial fixture preceded the expanded-domain and request checks above.

Monthly and left wall can run in either order on the same admitted snapshot,
cutoffs and report contract. The old retained queue stays held. The
[candidate profile](../../../data/synthetic/phase2_generation_v1/ccp_aim_pilot.csv)
uses 10,000 synthetic components across FY2036–FY2037. The
[candidate cutoffs](../../../data/synthetic/phase2_generation_v1/ccp_aim_pilot_cutoffs.csv)
sample months 3, 6, 12, 18 and 24. Monthly processes the intervening closes
and both configurations produce the same report set at the selected cutoffs.

Keep broad right-wall coverage and treat the existing 21 views as the
starting inventory. Payroll and taxes broaden the source environment with
their own events, roles and dimensions. Example AIM questions exercise the
environment without setting its schema or report inventory. Preserve
event-level detail, lineage and explicit links across roles so AIM can
answer unanticipated questions. For CCP, declare the broad right-wall
build and capture whether each request can use retained products or needs
additional processing, including any replay.

Check PO-to-payment links, multiple commitments, commitments open across
the June fiscal close, and expenditure and revenue coverage before freezing
the pilot. Size later populations after measuring detail bytes and elapsed
time. Preserve old-run controls, metrics and receipts. Preserve successful
reports and canonical inputs until their AIM use and replacement are verified.

**2026-12-06 — Four-run handoff review.**
The 49m14s generation-to-corpus handoff included 46m50s of machine sleep.
Use one coordinator-level keep-awake assertion, one snapshot admission
receipt and input integrity checks on each consumer's existing read. Keep
cutoff exports and source assessment outside financial launch dependencies.
The [audit](../../../docs/VERIFICATION_AUDIT_REGISTER.md#admission-and-handoffs-for-the-four-corpus-configurations)
records which checks to retain, reuse or move. The four-run controller still
needs this contract wired and timed on a fixture.

The retained-snapshot sequence uses the report completion receipt and one
admitted recovery catalog for preliminary monthly and annual posting and the
right-wall build. It has no source regeneration, payload preflight reread or
another reporting extract in the measured posting batch. The left-wall
required-answer replay and right-wall request fallback remain open.

The owner set the follow-up order to left wall, monthly, annual, then right
wall. The prior reporting run published PASS for all eight IPID extracts
and the cross-partition reduce. The waiting coordinator remains held. The
[preliminary plan](../../../data/synthetic/phase2_generation_v1/left_wall_preliminary.csv)
uses fiscal years as arrival steps: FY2031–FY2032 and FY2031–FY2033. The
cutoffs match the admitted synthetic calendar. Late arrival and retroactive
corrections move to Phase 3.

The 14-year report used about 80 minutes and 77 GiB. Two later prefixes
would exceed the current storage allowance at that run’s output density.
The plan projection has been checked for both cutoffs and all eight IPID
partitions. The existing partitioned report fixture published PASS with
four lanes. This verifies the reporting wrapper, while the full replay
remains gated: the expanded extractor requires both the journal and
posted movement balances. Route these ordered outputs by IPID in their
existing producer writes. The one-time recovery path adds a detail read
and is outside this launch plan. The critical path is the slowest source
prep and posting wave, then the cutoff-wide IPID extracts and the compact
reduce. Start each posting lane as its required ordered inputs commit.

The owner confirmed time partitions inside each IPID range. The
[method note](../../../docs/BOB_METHOD_NOTE_CKB_EFFICIENCY.md#time-partitions-within-ipid-ranges)
records physical pruning and shared reads for the selected output set. The
retained catalog can select whole fiscal years today. Its yearly journal and
IL files do not expose independent monthly segments. Reconfigure monthly
with native monthly segments and verified prior-state handoffs. Compare
monthly and annual posting on matching input prefixes, then repeat each
configuration at matched workload points. Keep the build and incremental
measurements separate and retain replicate dispersion for the canyon curves.

Retired two failed payloads after checking the committed plan and manifests.
Preserved failure evidence under the run’s `failed-attempt-cleanup-evidence`.
The successful report and shared IPID partitions remain available.

**2026-12-06 — Four-configuration pass placement review.**
The monthly rehearsal ran steps 3, 20 and 21 on the same prepared SJEs.
The owner approved producing the GL and permutation artifacts in the posting
run and excluding reads for those auxiliary outputs from CCP costing.
Produce both outputs through the existing posting read. A second SJE scan
for either output is outside the agreed design. Preserve observed workflow
timing and verify the reduce reads only the statistical partials.
The four-configuration driver already places GL and permutations in the
right-wall branch. The
[post-run work list](../../../TODO.md#immediate-follow-up-after-the-current-monthly-corpus-pass-track-d)
records the measurement boundary, the step 21 diagnostic,
and same-snapshot artifact checks for downstream consumers. The current
driver still needs the launch fixes below before it can verify this split.

**2026-12-05 — Four-configuration Paper 1 launch preflight.**
The intended order is monthly IL, annual IL, source replay, then GL plus
permutations. The verified FY2031–FY2044 snapshot contains 4,789,872 SJE
legs. The discussed 200-million-leg target requires 41.75 times that volume. No
verified larger synthetic snapshot was found. The existing queue passes
the removed reporting `--workers` option, and expanded IL posting
rejects annual granularity. Both guards were reproduced without starting
engine work. The older left-wall branch serves four SJE views and still
needs the required-answer replay contract. The queue has not launched.

**2026-12-05 — FY2031–FY2044 synthetic corpus, reporting and AIM stages completed.**
Commit `65922fb` processed 2,394,936 synthetic source records into
4,789,872 SJE legs. All 42 annual envelope checks and 14 yearly ledger
checksum controls passed. The corpus took 18m 16s. General reporting
verified the same 4,648,370 ledger rows and published with zero
reconciliation failures after a 21m 01s extract and 1s reduce.
AIM1 ran in all years. AIM4 missed its threshold and AIM3 had one
observed outcome class. Cleanup was deferred. This is the 10,000-component
synthetic workload, below the historical hundreds-of-millions SJE scale.

**2026-12-05 — Dashboard keeps fiscal-year steps visible after posting.**
Synthetic preparation uses a separate receipt panel. The corpus grid
keeps the six SJE and posting cells for each year. General reporting
has its own stage status, sourced from its actual output directory.
Both layouts were checked against the live FY2031–FY2044 run.

**2026-12-05 — Documented the CKB break-scoped reference join.**
The layer execution model records when to combine an ordered reference
merge with an in-group lookup, how to resolve dated versions, and how
to size the active group under skew.

**2026-12-05 — Full synthetic snapshot generated and verified for launch review.**
The frozen calibrated workload contains 10,000 components across FY2031–FY2044
and 2,394,936 financial source records. Both inspections checked all 42
annual envelopes and 987 package hashes. The corpus admission verifier
checked 882 financial inputs. The 2,324,185 contract records are ordered
by IPID and contract ID. The largest owner group has 69,178 contracts.
Reporting now looks up contracts by ID within the active IPID. Its final
frozen build reproduced the two-year report and passed 22 tests. The new
run root has about 282 GiB free. The measured corpus, general reporting
run and AIM remain unlaunched.

**2026-12-05 — Contract reference now joins in IPID order.**
Generation publishes `ContractDimension.csv` with IPID first, sorted by
IPID and contract ID. The reporting k-way merge reads that reference
directly and checks its order. On the two-year fixture, the same 800-block
cap that refused the prior delivery passed with the ordered reference.
The 809 contract index blocks were removed, leaving 31 blocks for other
references. Source inputs, assignment streams and financial reporting
outputs matched the prior fixture. Full-scale validation remains pending.

**2026-12-05 — Pre-launch review found a contract dimension scale risk.**
The two-year synthetic input receipt, journal reconciliation, expanded
ledger checksums, and completed reporting handoff passed. Reporting
indexed the contract dimension in 809 IPID blocks for 840 contract
records. An 800-block cap reproduced a clean refusal to publish. The
normal cap is 100,000 blocks per input. Before full admission, the
contract reference needs IPID-ordered delivery or representative
evidence that another bounded delivery fits. AIM testing is deferred
until after the corpus run. Full generation, the measured run and cleanup
remain on hold. All 100 main Scala sources compiled together. The
verified fixture and the launch build have separate receipts.

**2026-12-05 — Corpus dashboards follow selected workflow stages.**
The HTML and terminal dashboards share a receipt reader for generation,
per-year corpus work, cross-year views, expanded ledger checksums, final
source reconciliation, AIM and post-AIM cleanup. The optional stage
directories select which jobs to show. Corpus logs and markers are
matched by run stamp.

**2026-12-05 — Expanded monthly corpus wrapper passes two-year acceptance.**
The verified synthetic FY2031–FY2032 fixture ran via the full launcher with
`--ilLayout expanded`. The SJE views read 448 journal rows, both GL files
matched legacy byte for byte, and the posting-dependent control reader
verified all 304 IL rows. Each year reached the reader after its posting
commit under shared admission. The source financial gate passed and the
archive retained the control CSVs. This verifies the yearly layout and
checksum handoff. Partitioned reporting and the AIM handoff remain open.

**2026-12-05 — Durable opaque range routing exercised after the annual merge.**
The Scala router publishes a partition manifest and payment, PO and revenue
trees bounded by contiguous opaque ID ranges. Each fixture year preserved
all 224 journal rows and produced the same 152 expanded IL rows through
the existing posting engine. The router holds one writer per domain and
uses the existing sort order. Routing at the ARE exit, corpus admission
for partition consumers and representative sizing remain open.

**2026-12-05 — Full-corpus retention cleanup moved behind AIM.**
Full corpus commits suppress automatic pruning of completed generations.
S10 is a separate post-process with a plan-only default. It can archive
and remove superseded yearly and views generations after the same corpus's
AIM completion, while retaining the published and two newest generations.

**2026-12-05 — Streaming checksum handoff verified for the expanded IL control view.**
Expanded posting publishes a SHA-256 sidecar from its write stream. The
expanded monthly IL control view compares the digest during its normal
read and withholds publication on mismatch. Both fixture years passed
and a same-length corruption test was rejected. The next full-corpus
launcher and production report extraction still need this handoff wired.

**2026-12-05 — Period density measured on retained IL and journal outputs.**
Every expanded fixture key was active in one month. Legacy IL averages
about seven months per key in FY2031 and FY2044, but projecting the new
contract grain over the two committed journals gives one month per key.
This supports keeping measures together on active monthly rows for the
current expanded profile. Evidence and projection limits are recorded in
the verification audit register.

**2026-12-05 — Expanded monthly IL posts at the agreed 18-field grain.**
The opt-in layout streams the sorted journal into ledger rows keyed by
IPID, contract, commitment, event type, and accounting coordinates. It
embeds direction-separated movement statistics and separate opening and
closing fields. Both generated fixture years passed source controls and
byte-identical GL checks. Each had 152 expanded rows versus 88 legacy rows.
Annual/opening input, the expanded IL reporting reader, checksums and
partitioned posting remain open.

**2026-12-05 — Recorded a lead-entity design principle.**
The [partition gate](ARE_PARTITION_AND_NO_SORT_REPORTING_GATE.md#choosing-the-lead-entity-and-ckb-break-owner-principle-2026-12-05)
now distinguishes IPID-led single-owner contracts from a contract-led
layout for multiparty participation. Group size and skew inform the
execution break. Participant roles, dates and amount attribution govern
the relationship grain. The next corpus scope is unchanged.

**2026-12-05 — Next-corpus scope review drafted.**
The [pre-launch review](../../../docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md#pre-launch-scope-review-2026-12-05)
identifies source-freeze decisions, partition and reconciliation gates,
and the outstanding posting-to-reporting handoff. The wrapper's early SJE
views do not exercise posting-derived checksum verification. The proposed
scope is open for owner decision.

**2026-12-05 — Streaming checksum verification assigned to next full corpus run.**
S9 now requires the posting writer digest and reporting reader comparison
as part of reconciliation on the next full corpus run. The bounded chain
must exercise a mismatch first. Synthetic source preparation is independent.
Implementation and execution of this check remain pending.

**2026-12-05 — FY2031 agency-unattributed replay passes and exposes revenue skew.**
The committed synthetic journal's 73,426 zero rows were routed to one
agency-unattributed ID for agency 101. All 36,713 changed journal pairs
balanced, all 342,242 rows have routable IDs, and the replay GL was
byte-identical to the validated baseline. Four candidate ranges split the
PO and payment traffic, but all 63,386 revenue rows share one ID and land
in one range. Evidence is in `session-run.tmp/s3-fy2031-agency-replay-20261205/`.
The replay uses existing committed SJEs. Production TTL identity assignment
and per-partition posting remain open.

**2026-12-05 — Opaque ranges verified on a bounded journal.**
The Scala range profiler tests exact fixed-width cut points and reports
rows, distinct IDs, and the largest ID group by source system and range.
All six fixture rows route under four candidate ranges. The hash-verified
FY2031 synthetic journal has 73,426 zero-sentinel rows out of 342,242,
including 63,386 revenue and 10,040 payment rows. The common ID shape is
therefore incomplete on that input. Production partition counts, routing,
and posting comparisons remain open.

CCP means Cost Curve Point. It identifies a measured or proposed workload/capability
configuration, not a guaranteed cost minimum.

Updated 2026-11-15. Former Track B1 is a workstream inside the
[primary experiment](../STATUS.md). This is a navigation change, not track closure,
a new measurement or a claim that a cost minimum has been demonstrated.

## Evidence to use

- Original expense/purchase-order (PO) baseline: tag `companion-measured-baseline-20261111`
  (`c3667e4`); [baseline record](../../../docs/COMPANION_BASELINE_RECORD_2026-11-12.md).
  The 74 named final files and 14 merged Standard Journal Entry (SJE) file hashes matched between the two
  compared Monthly executions. Earlier layouts are not isolated CCP replicates.
- Expanded expenditure/revenue/PO runs: evidence checkpoint `17bd5e7`;
  [queue receipt](../../../data/test_evidence/intel_preflight_20261113/README.md).
  All three validated; 46 compared final-product hashes matched. This is one
  workload at Monthly, not three different cost points. Combined source-transformation (TTL) totals
  have legacy expenditure labels; verify source families independently.
- Separate expanded reporting failed on the zero-vendor row guard:
  [failure](../../../data/test_evidence/reporting_corpus_20261114/README.md).
  Later [identity-recovery fixture](../../../data/test_evidence/identity_recovery_20261114/README.md)
  and [bounded component pilot](../../../data/test_evidence/component_pilot_0304_20261115/README.md)
  exercise revised handling, not a successful corpus reporting run.
- The [Mix design](../../../docs/COST_GRAPH_DESIGN.md) combines measured constants
  with assumed rates/query volumes. Annual sizing and dense permutation capacity
  are not measured implementations of alternative systems. CCP4/CCP5 have fixture
  evidence, not comparable corpus cost points. The target GenevaERS runtime gaps stay open.

**2026-12-03 IL reconciliation gate (declaration only):** posting, the IL producer, should emit
the exact per-key reconciliation from its existing match-merge, replacing the Bash/awk
`sje_balance` re-scan that holds ~55% of prep/chain slot time. Reporting reuses the same class
only when it reads SJEs. See [IL_RECONCILIATION_GATE.md](IL_RECONCILIATION_GATE.md). No code
changed; implementation waits for run `20261203_035700`. Saving is an unmeasured hypothesis.


**2026-12-03 08:42 AZT Phase 2 plan (planning only):** owner direction to fix the IL model
(anchor IPID/Contract/Commitment/Event Type, wider measure set, monthly IL reporting without SJEs)
and the reconciliation before running any new cost curves, and to rerun synthetic generation if
needed. AIM iteration comes first; cost curves run near last on a new baseline. See
[PHASE2_PLAN.md](PHASE2_PLAN.md). No code, script or schema changed.

**2026-12-03 09:40 AZT IL model, key comparison and hash gate declared (no code changed):**
[IL_MODEL_AND_KEY_GATE.md](IL_MODEL_AND_KEY_GATE.md). Findings: the posting sort and match-merge glue
the 15 key fields with no separator; the FY09 merged file breaks tuple order at row 46,092, and every
posted ledger FY03–FY12 checked has about 1,000 to 1,900 adjacent keys out of tuple order; the sort
engine's declared type (`CH`/`NU`) and order (`A`/`D`) are validated but never used in comparison.
The reporting sort (about 275 slot-minutes, 93 GB) exists because reporting needs tuple order. Owner
decisions: field-by-field comparison, hash on write and confirm on read, reporting reads posting
output, lineage is not a reporting input, RBA indexes are outputs, commitment and event type are in
the IL key.

**2026-12-03 12:02:25 AZT (UTC−07:00) Implementation completed:**
- `SortEngine.scala`: Implemented field-by-field tuple comparator respecting `typeCode` (`CH`/`NU`) and `order` (`A`/`D`), eliminating string concatenation and prefix collisions.
- `post.scala`: Aligned match-merge keys to field-by-field tuple order with null-separated keys; implemented FY period override (`--periodGranularity annual` / `--postGranularity annual`) dynamically mapping periods to `YYYY` from monthly SJEs without re-prep.
- `ReportingRanges.scala`: Fixed partition quantile skew (strictly increasing cut points) eliminating Worker 2 tail; removed mandatory `.origin` sidecar requirement for reporting.
- `scripts/run_reporting.sh`: Eliminated global wave extract barrier in favor of concurrent per-worker `extract_$i -> reduce_$i` pipelining.
- `scripts/run_four_configurations.sh`: Created multi-configuration driver managing Monthly IL, Annual IL, Left Wall, and Right Wall.



**2026-12-04 07:51 AZT Key-order specs resolved; full corpus run `20261204_072521` running (build `345cae8`):**
`CKBViews` now compares keys with `SortEngine.compareKeys`, so SortEngine, post and CKBViews share one
tuple order; suite 379 pass, 0 fail, 10 canceled. The run uses `--lanes 4 --reportWorkers 4`, `chainWidth` 4,
ttl type B. It is in progress and unmeasured at this point; the reporting path (append-only spill,
sort-then-stream reduce, repartitioning) has not yet run on real data. See `SESSION_HANDOFF.md`.


## Next work and decisions

Follow the primary experiment's versioned synthetic-design and admission sequence.
Before new cost claims, select comparable workloads/retained outputs and a reference
layout; separate engine, sorts, orchestration, controls and storage. Record actual
physical passes and per-process peak memory. Do not derive a pass count from a
logical layer or interpret wall-time proxies as CPU.

Open: CCP replicates, annual-granularity measurement, reconciled Control comparison,
common I/O measure, independently sourced rates and model sensitivity, and exact
retained-output scope. Broader allocation/reclass work belongs to Phase 3; it is
not a prerequisite added by this page. Larger execution is outside this session.

Open tasks remain in [TODO.md](../../../TODO.md). Use the
[prior B1 status](../../../docs/archive/collaborator_review_2026-11-15/tracks/B1-cost/STATUS.md)
for historical layout/timing details and superseded next actions, not current queue
instructions. [Measurement contract](../../../docs/MEASUREMENT_AND_LOGGING.md)
and relevant audit entries govern any implementation or measurement change.
