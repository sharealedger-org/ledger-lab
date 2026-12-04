# Track D / CCP: Cost and capability measurements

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
