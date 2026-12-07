# Next Session Plan — ReportingPass Hierarchical Views

**Written:** 2026-12-03 06:12 AZT (UTC−07:00)
**Author:** Bob (agent session, Dec 3 2026)
**Context:** End of session that designed and partially implemented MilmSession.
Read `docs/MILM_DESIGN.md` §"Cross-hierarchy tuple model" and `tracks/D-experiment/aim/STATUS.md` before starting.

---

## What was decided this session

The `MilmSession` infrastructure (three output modes: BI table, anomaly surface, narrative) exposed a fundamental gap: the session needs pre-aggregated observation files to load quickly at interaction time. Loading and aggregating 3.87M rows from `relationships.csv` on every session open causes OOM in tests and would make the interaction layer unusable.

The right fix is to produce a **family of hierarchical views during the corpus pass** — the engine already scans everything once, the aggregation cost is negligible, and each pre-built file loads in milliseconds at session time.

**Decision: add five new outputs to `ReportingPass.closeVendor()` and one to `transStandardize`.**

---

## The view family to produce

### From `ReportingPass` (new writers in `closeVendor()`)

| File | Key | Rows (est.) | Purpose |
|---|---|---|---|
| `aim_summary.csv` | `(fiscal_year, event, nigp_class)` | ~hundreds | Trial balance — top of everything. BI on-ramp slide. |
| `aim_by_agency.csv` | `(fiscal_year, event, nigp_class, agency_name)` | ~tens of thousands | Government hierarchy root — which agency spent what. |
| `aim_by_vendor.csv` | `(fiscal_year, event, nigp_class, vendor_id)` | ~hundreds of thousands | Procurement hierarchy root — which vendor supplied what. |
| `aim_tuples.csv` | `(vendor_id, fiscal_year, event, nigp_code, agency_name)` | ~1–3M | Full intersection — training grain for tuple model. |
| `aim_residuals.csv` | `(vendor_id, fiscal_year)` | ~473K | Committed vs posted gap — Kepler residual source. |

### From `transStandardize` / TTL pass (new HashMap during raw source read)

| File | Key | Rows (est.) | Purpose |
|---|---|---|---|
| `aim_nigp_labels.csv` | `nigp_code` | ~5,000 | NIGP code → first observed description. Display labels. |

---

## How the session uses these

The session starts at the coarsest grain and steps down as dimensions are bound:

```
Unbound session             → aim_summary.csv        (hundreds of rows, instant)
bind(NigpClass=94)          → aim_by_agency.csv      (filtered to class 94, fast)
bind(AgencyName=Dillwyn)    → aim_by_vendor.csv      (filtered, fast)
bind(VendorId=809173805)    → aim_tuples.csv          (filtered vendor, manageable)
bind(FiscalYear=2014)       → aim_tuples.csv row      (single observation)
```

The session **never aggregates** — it only selects from the right pre-built file. The engine did the aggregation during the corpus pass when it had everything in memory.

The Kepler residual join (`aim_residuals.csv`) is loaded once at session open and joined to any observation when `VendorId` is bound.

The NIGP label sidecar (`aim_nigp_labels.csv`) resolves display names for the anomaly surface and narrative outputs without storing labels in scored data.

---

## Implementation plan

### Step 1 — Architecture gate
Before touching `ReportingPass`, declare the new materialization point in `docs/AGENTIC_ARCHITECTURE_GATES.md`. The gate should record:
- Workload: five new output files from the same `closeVendor()` pass
- CKB placement: analytical output, not part of the measured financial path
- Materialization profile: bounded per-vendor aggregation, written once per vendor close
- Controls: row counts in `extract_metrics.csv`, header validation on load

### Step 2 — `aim_summary.csv` and `aim_by_agency.csv` in `ReportingPass`

In `closeVendor()`, after the `relationships.foreach` block (line ~225), add two new `reportSums` accumulators:

```scala
// Accumulate during relationships.foreach:
//   summaryKey = (fy, event, nigpClass)       → (amount, vendorSet, agencySet)
//   agencyKey  = (fy, event, nigpClass, agencyName) → (amount, vendorSet)
// nigpClass = commodity.take(2) when commodity is numeric, else commodity
// agencyName = lookup("aRefAgencyCSV.txt", agency) result (already loaded)
```

Write at `closeVendor()` time — same pattern as the existing `relationOut.println` on line ~229.

**Schema for `aim_summary.csv`:**
```
fiscal_year, event, nigp_class, total_amount, vendor_count, agency_count, row_count
```

**Schema for `aim_by_agency.csv`:**
```
fiscal_year, event, nigp_class, agency_name, total_amount, vendor_count, row_count
```

### Step 3 — `aim_by_vendor.csv` in `ReportingPass`

Same pattern, different key: `(fy, event, nigpClass, vendorId)`. vendorId is `current` (the outer vendor loop variable).

**Schema for `aim_by_vendor.csv`:**
```
vendor_id, fiscal_year, event, nigp_class, total_amount, agency_count, row_count
```

### Step 4 — `aim_tuples.csv` in `ReportingPass`

Finest grain needed. Key: `(vendorId, fy, event, nigpCode, agencyName)`. Sum `absolute_amount`, count rows. This replaces the need to ever scan `relationships.csv` at session time.

**Schema for `aim_tuples.csv`:**
```
vendor_id, fiscal_year, event, nigp_class, nigp_code, agency_name, total_amount, row_count
```

### Step 5 — `aim_residuals.csv` in `ReportingPass`

At `closeVendor()` time, `m.movementValues` already has `committedAmount` (index 3 in the sequence, `poAmount`) and `b.balanceValues` has `debitAmount` (index 0). The residual is `|committedAmount - |debitAmount||`.

**Schema for `aim_residuals.csv`:**
```
vendor_id, fiscal_year, committed_amount, posted_amount, residual
```

One row per `(vendorId, fy)` — same cardinality as `aim_movements.csv`.

### Step 6 — `aim_nigp_labels.csv` in `transStandardize`

During the TTL pass that reads raw source records, `NIGPDESCRIPTION` is column 14 (0-indexed) in the tab-delimited source format. Add a `mutable.HashMap[String, String]` accumulating `nigpCode → firstSeenDescription`. Write to `aim_nigp_labels.csv` after the main pass completes.

This is in `transStandardize.scala` or `standardizeAndSort.scala` — read the file first to find the right injection point.

**Schema for `aim_nigp_labels.csv`:**
```
nigp_code, description
```

### Step 7 — Wire `MilmSession` to load from these files

Replace the `loadObservations` helper (which currently streams and aggregates `relationships.csv`) with a loader that reads `aim_tuples.csv` directly — already pre-aggregated, bounded, fast.

Add a `MilmSession.loadFromReport(reportPath: String)` factory that:
1. Loads `aim_tuples.csv` → `Vector[TupleObservation]` (the full observation set)
2. Loads `aim_residuals.csv` → `Map[(vendorId, year), BigDecimal]` (via `MilmResidualJoin`)
3. Annotates observations with residuals via `MilmResidualJoin.annotate`
4. Builds `MilmTupleIndex` from the annotated observations
5. Opens a session via `MilmSession.open`

This factory is the standard entry point for all live session use.

### Step 8 — Run the corpus pass

```bash
# From 02-foundation/va_pipeline/
./run_phase2_measured_v2.sh   # or equivalent — same script, new REPORT/ stamp
```

The new outputs appear in the REPORT/ directory alongside the existing files. No change to the measured financial path.

### Step 9 — Run `MilmSessionSpec` live gate

The live gate (test 16) should now pass cleanly using `loadFromReport` instead of streaming `relationships.csv`. Verify all 15 fixture tests and the live gate pass. Confirm:
- `aim_summary.csv` row count logged in test output
- Anomaly surface rank-1 is in a non-healthcare agency
- BI table and anomaly surface produce different rank-1 observations

---

## What is NOT in scope for this session

- Python tuple model (scoring/training) — requires `aim_tuples.csv` to exist first
- `MilmCrossInstrumentRanker` spec — the `MilmCrossInstrumentRankerSpec.scala` file exists but its live gates have not run; defer until after the corpus pass
- Any change to the measured financial engine path — these are analytical outputs only
- Publishing the Zenodo record — that's a manual step, do it before starting the corpus pass

---

## Files to read before coding

1. `docs/AGENTIC_ARCHITECTURE_GATES.md` — gate declaration format
2. `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingPass.scala` — lines 100–260 (the writer declarations and `closeVendor()` loop)
3. `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/standardizeAndSort.scala` — the TTL/source-read pass
4. `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmSession.scala` — the session factory location
5. `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmResidualJoin.scala` — the residual join (already built)

---

## Key paths

| Path | Note |
|---|---|
| `docs/MILM_DESIGN.md` §"Cross-hierarchy tuple model" | Full design rationale |
| `tracks/D-experiment/aim/STATUS.md` | Current AIM track status |
| `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmSession.scala` | Session infrastructure (built this session) |
| `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmTupleIndex.scala` | Tuple index with residual support (built this session) |
| `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmResidualJoin.scala` | Residual join (built this session) |
| `$HOME/workspace/va_fresh_root/output_full/REPORT/` | Current corpus REPORT/ output (stamp 20261202_082648) |
| `zenodo_eva_ref_progress.json` | Zenodo upload progress (18/18 complete, record 24709912) |
