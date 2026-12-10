# Architecture Gate Declaration: AIM-v1 Engine Admission

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

**Declared:** 2026-12-01
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Depends on:** [`EVA_SOURCE_PREP_GATE.md`](EVA_SOURCE_PREP_GATE.md) (source preparation — completed 2026-12-01)

---

## 1. Research Question

Does information destroyed by the posting step carry predictive signal that the
pre-posting commitment layer preserves?

The AIM-v1 run feeds the prepared synthetic corpus through the existing financial
engine and produces GL and ledger outputs whose archetype composition can be
compared against the truth sidecar. The engine is not modified; this is the same
TTL → ARE → CKB pipeline used for Phase 2.

---

## 2. Workload Identity

| Field | Value |
|---|---|
| Workload label | `aim-v1` |
| Source corpus | `data/aim_source_prep_v1/` (EvaSourcePrep output, 2026-12-01) |
| Input files | `eva_prep_sources/VA_opendata_FY20{31..44}.txt` (14 files, 26,838 rows each) |
| Truth sidecar | `eva_source_truth.csv` — never engine-scanned |
| Fiscal year range | FY31–FY44 (synthetic; matches Phase 2 pipeline configuration) |
| Total source rows | 375,732 (26,838 vendors × 14 years) |
| Engine steps | `2p,3,20,21` (PO-only: PO standardize + post + GL + permutation; no expenditure files so `ttl` and `2m` are omitted) |
| Workers | 4 (reporting phase) |
| Profile | `aim-v1` |

---

## 3. Input Paths

```
data/aim_source_prep_v1/
  eva_prep_sources/
    VA_opendata_FY2031.txt  ..  VA_opendata_FY2044.txt   ← engine input (PO source)
  eva_source_truth.csv                                   ← sidecar, never in engine path
  PREP_COMPLETE                                          ← gate marker
  prep_metrics.csv
```

The `eva_prep_sources/` directory is passed as `--poPath` to `run_pipeline.sh`
step `2p`. No APA expenditure payment files are needed; the AIM corpus is PO-only.
Steps `ttl` (expenditure transform) and `2m` (merge payment + PO) are omitted.
Step `2p` produces all PO SJEs; step 3/20/21 reads the PO file directly via the
one-read rule (no merged file → reads all `SortedJEFY{yy}*.csv` including the
PO file).

---

## 4. Archetype-Retention Controls

After the run completes, the validation script checks that archetype signals are
preserved in the commitment layer and lost/transformed in the posted layer, using
`eva_source_truth.csv` as the reference.

Minimum acceptance criteria (declared before run):
- SEASONALITY vendors (5,587): ≥ 50% of commitment SJEs must carry Q1 ordered dates
- FRICTION vendors (2,646): ≥ 50% of commitment SJEs must carry a revision-suffix PO number
- NO_INFORMATION_LOSS vendors (17,975): commitment and payment dates/amounts are identical by construction
- COMMITMENT_MISLEADS vendors (629): Q1 commitment date + non-Q1 payment date present

---

## 5. What This Does NOT Establish

- Does not modify the existing Phase 2 synthetic corpus or its measurements
- Does not establish a new CCP cost point
- Does not replace the Phase 2 measured run; runs in a separate output root
- The truth sidecar is never placed in an engine-scanned path

---

## 6. Admission Prerequisites

- [x] `data/aim_source_prep_v1/PREP_COMPLETE` exists
- [x] `eva_source_truth.csv` row count = 28,746 (assigned + excluded)
- [x] 14 source files present, named `VA_opendata_FY20{31..44}.txt`
- [x] 375,732 total source rows (26,838 vendors × 14 years)
- [x] 213 Scala tests pass on current build
- [ ] Disk admission: ≥ 40 GiB free before launch
- [ ] Frozen build classpath captured before launch

---

## 7. Run Command

```bash
bash scripts/run_aim_measured_v1.sh \
  --inputs data/aim_source_prep_v1 \
  --frozen session-run.tmp/frozen_build_aim_v1 \
  --out session-run.tmp/aim_v1_run_<date> \
  --years 31,32,33,34,35,36,37,38,39,40,41,42,43,44 \
  --workers 4
```

Freeze the build first (already done at `session-run.tmp/frozen_build_aim_v1/`):
```bash
mkdir -p session-run.tmp/frozen_build_aim_v1
cd 02-foundation/va_pipeline && sbt "export runtime:fullClasspath" \
  | tail -1 > ../../session-run.tmp/frozen_build_aim_v1/classpath.txt
echo "aim-v1-$(git rev-parse HEAD)" > ../../session-run.tmp/frozen_build_aim_v1/BUILD_ID
```

**Step list change (applied 2026-12-01):** original gate said `ttl,2p,2m,3,20,21`
but `ttl` finds no expenditure files and `2m` then fails because it falls back to
expecting `SortedJEFY{yy}q1exp.csv`. Corrected to `2p,3,20,21` — PO-only path.
